package com.freelanceplatform.backend.task

import com.freelanceplatform.backend.account.UserRepository
import com.freelanceplatform.backend.account.UserRole
import com.freelanceplatform.backend.agreement.AgreementRepository
import com.freelanceplatform.backend.application.TaskApplicationRepository
import com.freelanceplatform.backend.application.TaskApplicationService
import com.freelanceplatform.backend.message.ConversationRepository
import com.freelanceplatform.backend.order.OrderEventKind
import com.freelanceplatform.backend.order.OrderRepository
import java.time.Instant
import org.springframework.data.repository.findByIdOrNull
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException

@Service
class TaskService(
    private val userRepository: UserRepository,
    private val taskRepository: TaskRepository,
    private val applications: TaskApplicationRepository,
    private val orders: OrderRepository,
    private val applicationService: TaskApplicationService,
    private val conversations: ConversationRepository,
    private val agreements: AgreementRepository,
) {
    @Transactional
    fun createDraft(
        customerId: Long, title: String?, description: String?, budget: TaskBudget? = null, options: TaskOptionsRequest? = null,
    ): Task {
        val customer = requireNotNull(userRepository.findByIdOrNull(customerId)) {
            "Customer not found"
        }
        require(customer.role == UserRole.CUSTOMER) {
            "Only customers can create tasks"
        }
        val draftTitle = title?.trim()?.takeIf { it.isNotEmpty() }
        val draftDescription = description?.trim()?.takeIf { it.isNotEmpty() }
        validateDraft(draftTitle, draftDescription)
        return taskRepository.save(
            Task(
                customerId = customerId,
                title = draftTitle,
                description = draftDescription,
            ).also { task ->
                budget?.let(task::updateBudget)
                options?.let(task::updateOptions)
            },
        )
    }

    @Transactional
    fun publishTask(taskId: Long, customerId: Long): Task {
        val task = taskRepository.findByIdAndCustomerId(taskId, customerId)
            ?: throw TaskNotFoundException()
        task.publish()
        orders.record(taskId, null, customerId, OrderEventKind.PUBLISHED)
        return task
    }
    @Transactional(readOnly = true)
    fun listFeed(q: String, category: TaskCategory?, pricingType: PricingType?, budget: BudgetFilter?, after: String?, limit: Int): TaskFeedResponse {
        require(q.length <= 120 && limit in 1..50) { "Поиск принимает до 120 символов и от 1 до 50 задач на страницу." }
        val cursor = TaskFeedCursor.parse(after)
        val all = taskRepository.findFeedPage(
            q.trim(), category?.name.orEmpty(), pricingType?.name.orEmpty(), budget?.name.orEmpty(),
            cursor?.publishedAt ?: Instant.EPOCH, cursor?.id ?: 0, limit + 1,
        )
        val page = all.take(limit)
        val counts = applications.countsForTasks(page.map { checkNotNull(it.id) })
        return TaskFeedResponse(
            page.map { it.toResponse(counts[it.id] ?: 0) },
            if (all.size > limit) TaskFeedCursor.encode(page.last()) else null,
        )
    }

    @Transactional(readOnly = true)
    fun listCustomerTasks(customerId: Long): List<Task> =
        taskRepository.findAllByCustomerIdOrderByIdDesc(customerId)

    @Transactional(readOnly = true)
    fun getPublishedTask(taskId: Long, viewerId: Long? = null): Task =
        taskRepository.findByIdOrNull(taskId)?.takeIf {
            it.status != TaskStatus.DRAFT && (it.publicationVersion > 0 || it.customerId == viewerId)
        }
            ?: throw TaskNotFoundException()

    @Transactional(readOnly = true)
    fun getTaskDetails(taskId: Long, userId: Long): TaskDetailsResponse {
        val user = userRepository.findByIdOrNull(userId) ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED)
        val task = getPublishedTask(taskId, userId)
        return TaskDetailsResponse(
            task = describeTasks(listOf(task)).single(),
            isOwner = task.customerId == userId,
            applicationState = if (user.role == UserRole.FREELANCER) {
                applicationService.stateForFreelancer(task, userId)
            } else {
                null
            },
            canEdit = task.customerId == userId && canEdit(task),
            conversationId = conversations.findForTask(taskId, userId),
            hasAgreement = agreements.isParticipant(taskId, userId),
        )
    }

    fun canEdit(task: Task): Boolean =
        task.status == TaskStatus.OPEN && !applications.hasApplications(checkNotNull(task.id))

    @Transactional(readOnly = true)
    fun getEditableTask(taskId: Long, customerId: Long): Task {
        val task = taskRepository.findByIdOrNull(taskId)?.takeIf { it.customerId == customerId }
            ?: throw TaskNotFoundException()
        if (task.status != TaskStatus.DRAFT && !canEdit(task)) {
            throw TaskEditConflictException("Эта задача больше недоступна для редактирования.")
        }
        return task
    }

    fun describeTasks(tasks: List<Task>): List<TaskResponse> {
        val counts = applications.countsForTasks(tasks.map { checkNotNull(it.id) })
        return tasks.map { it.toResponse(counts[it.id] ?: 0) }
    }

    @Transactional
    fun updateDraft(
        taskId: Long,
        customerId: Long,
        title: String?,
        description: String?,
        budget: TaskBudget? = null,
        options: TaskOptionsRequest? = null,
        expectedVersion: Int? = null,
    ): Task {
        val task = taskRepository.findByIdAndCustomerId(taskId, customerId) ?: throw TaskNotFoundException()

        val isOpen = task.status == TaskStatus.OPEN
        if (!isOpen && task.status != TaskStatus.DRAFT) {
            throw TaskEditConflictException("Эта задача больше недоступна для редактирования.")
        }
        if (isOpen) {
            if (applications.hasApplications(taskId)) {
                throw TaskEditConflictException("Задачу уже нельзя изменить: на неё откликнулись.")
            }
            if (expectedVersion != task.publicationVersion) {
                throw TaskEditConflictException("Задачу уже изменили. Откройте свежую версию перед сохранением.")
            }
        }

        val updatedTitle = (title ?: task.title)?.trim()?.takeIf { it.isNotEmpty() }
        val updatedDescription =
            (description ?: task.description)?.trim()?.takeIf { it.isNotEmpty() }

        validateDraft(updatedTitle, updatedDescription)
        task.title = updatedTitle
        task.description = updatedDescription
        budget?.let(task::updateBudget)
        options?.let(task::updateOptions)
        if (isOpen) task.recordPublicationEdit()
        return task
    }

    private fun validateDraft(title: String?, description: String?) {
        require(title != null || description != null) { "Для черновика заполните название или описание." }
        require(title == null || title.length <= 255) { "Название черновика должно быть не длиннее 255 символов." }
        require(description == null || description.length <= 20_000) { "Описание должно быть не длиннее 20 000 символов." }
    }
}
