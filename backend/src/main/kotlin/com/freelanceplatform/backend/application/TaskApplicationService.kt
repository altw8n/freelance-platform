package com.freelanceplatform.backend.application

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
) {
    @Transactional(readOnly = true)
    fun stateForFreelancer(task: Task, freelancerId: Long): TaskApplicationState {
        val ownApplicationId = applications.findApplicationId(checkNotNull(task.id), freelancerId)
        val selectedApplicationId = task.selectedApplicationId
        return when {
            selectedApplicationId != null && selectedApplicationId == ownApplicationId -> TaskApplicationState.SELECTED
            selectedApplicationId != null && ownApplicationId != null -> TaskApplicationState.NOT_SELECTED
            selectedApplicationId != null -> TaskApplicationState.CLOSED
            task.status != TaskStatus.OPEN -> TaskApplicationState.CLOSED
            ownApplicationId != null -> TaskApplicationState.SENT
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
        val task = tasks.findLockedById(taskId)?.takeUnless { it.status == TaskStatus.DRAFT }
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

        if (!applications.insert(taskId, freelancerId, request)) {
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

        return applications.findByTaskId(taskId).map { application ->
            application.copy(selected = application.id == task.selectedApplicationId)
        }
    }

    @Transactional
    fun select(taskId: Long, applicationId: Long, customerId: Long) {
        val task = tasks.findByIdAndCustomerId(taskId, customerId)
        if (task == null || task.status == TaskStatus.DRAFT || !applications.belongsToTask(taskId, applicationId)) {
            throw ResponseStatusException(HttpStatus.NOT_FOUND, "Отклик недоступен")
        }
        val currentSelection = task.selectedApplicationId
        if (currentSelection == applicationId) return
        if (currentSelection != null) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "Исполнитель уже выбран")
        }
        if (task.status != TaskStatus.OPEN) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "Задача закрыта для выбора исполнителя")
        }
        task.selectApplication(applicationId)
    }
}
