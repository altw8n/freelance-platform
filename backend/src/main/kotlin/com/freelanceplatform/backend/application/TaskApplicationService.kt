package com.freelanceplatform.backend.application

import com.freelanceplatform.backend.agreement.AgreementRepository
import com.freelanceplatform.backend.message.ConversationRepository
import com.freelanceplatform.backend.order.OrderEventKind
import com.freelanceplatform.backend.order.OrderRepository
import com.freelanceplatform.backend.profile.FreelancerProfileRepository
import com.freelanceplatform.backend.task.Task
import com.freelanceplatform.backend.task.TaskRepository
import com.freelanceplatform.backend.task.TaskStatus
import org.springframework.data.repository.findByIdOrNull
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException

@Service
class TaskApplicationService(
    private val tasks: TaskRepository,
    private val profiles: FreelancerProfileRepository,
    private val applications: TaskApplicationRepository,
    private val conversations: ConversationRepository,
    private val agreements: AgreementRepository,
    private val orders: OrderRepository,
) {
    @Transactional(readOnly = true)
    fun stateForFreelancer(task: Task, freelancerId: Long): TaskApplicationState {
        val own = applications.findByFreelancer(checkNotNull(task.id), freelancerId)
        return when {
            own != null -> own.state(task.status, task.selectedApplicationId)
            task.status != TaskStatus.OPEN -> TaskApplicationState.CLOSED
            !profiles.isReadyForApplications(freelancerId) -> TaskApplicationState.PROFILE_REQUIRED
            else -> TaskApplicationState.AVAILABLE
        }
    }

    @Transactional
    fun create(
        taskId: Long,
        freelancerId: Long,
        request: CreateTaskApplicationRequest,
    ) {
        val terms = request.terms.trim()
        if (terms.codePointCount(0, terms.length) !in 40..10_000) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Предложение должно содержать от 40 до 10 000 символов.")
        }
        val task = tasks.findLockedById(taskId)?.takeIf { it.publicationVersion > 0 }
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Задача недоступна")
        if (task.selectedApplicationId != null) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "Заказчик уже выбрал исполнителя")
        }
        if (task.status != TaskStatus.OPEN) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "Приём откликов завершён")
        }
        val viewedVersion = request.expectedTaskVersion ?: 1
        if (viewedVersion != task.publicationVersion) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "Заказчик обновил задачу. Проверьте новые условия перед отправкой.")
        }

        if (profiles.findLockedByUserId(freelancerId) == null || !profiles.isReadyForApplications(freelancerId)) {
            throw ResponseStatusException(
                HttpStatus.CONFLICT,
                "Для отклика добавьте в профиль имя, фамилию, хотя бы один навык и один проект",
            )
        }

        if (!applications.insert(taskId, freelancerId, request.copy(terms = terms))) {
            throw ResponseStatusException(
                HttpStatus.CONFLICT,
                "Вы уже откликнулись на эту задачу",
            )
        }
    }

    @Transactional(readOnly = true)
    fun listForCustomer(taskId: Long, customerId: Long): List<TaskApplicationResponse> {
        val task = tasks.findByIdOrNull(taskId)
        if (task == null || task.status == TaskStatus.DRAFT || task.customerId != customerId) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND, "Задача недоступна")
        }

        return applications.findByTaskId(taskId, task.status, task.selectedApplicationId)
    }

    @Transactional(readOnly = true)
    fun listMine(freelancerId: Long, selectedOnly: Boolean): List<MyTaskApplicationResponse> =
        applications.findMine(freelancerId, selectedOnly)

    @Transactional
    fun withdraw(taskId: Long, applicationId: Long, freelancerId: Long) {
        val task = tasks.findLockedById(taskId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Отклик недоступен")
        val own = applications.findByFreelancer(taskId, freelancerId)?.takeIf { it.id == applicationId }
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Отклик недоступен")
        val state = own.state(task.status, task.selectedApplicationId)
        if (state == TaskApplicationState.WITHDRAWN) return
        if (!canWithdrawApplication(state, task.status)) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "Этот отклик уже нельзя отозвать.")
        }
        applications.close(own.id, ApplicationClosureReason.WITHDRAWN)
    }

    @Transactional
    fun select(taskId: Long, applicationId: Long, customerId: Long) {
        val task = tasks.findByIdAndCustomerId(taskId, customerId)
        if (task == null || task.status == TaskStatus.DRAFT) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND, "Отклик недоступен")
        }
        val application = applications.findById(taskId, applicationId)
            ?: throw ResponseStatusException(HttpStatus.NOT_FOUND, "Отклик недоступен")
        val currentSelection = task.selectedApplicationId
        if (currentSelection == applicationId) return
        if (currentSelection != null) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "Исполнитель уже выбран")
        }
        if (task.status != TaskStatus.OPEN) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "Задача закрыта для выбора исполнителя")
        }
        if (application.closureReason != null) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "Этот отклик больше недоступен для выбора.")
        }
        task.selectApplication(applicationId)
        conversations.open(applicationId)
        val attemptId = agreements.open(taskId, applicationId)
        orders.record(taskId, attemptId, customerId, OrderEventKind.AGREEMENT_OPENED)
    }
}
