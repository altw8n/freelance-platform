package com.freelanceplatform.backend.task

import com.freelanceplatform.backend.account.AccountPrincipal
import com.freelanceplatform.backend.account.UserRepository
import com.freelanceplatform.backend.account.UserRole
import com.freelanceplatform.backend.agreement.AgreementRepository
import com.freelanceplatform.backend.application.TaskApplicationService
import com.freelanceplatform.backend.message.ConversationRepository
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException

@RestController
@RequestMapping("/api/tasks")
class TaskController(
    private val taskService: TaskService,
    private val userRepository: UserRepository,
    private val applicationService: TaskApplicationService,
    private val conversations: ConversationRepository,
    private val agreements: AgreementRepository,
) {
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun createDraft(
        @AuthenticationPrincipal principal: AccountPrincipal,
        @RequestBody request: CreateTaskRequest,
    ): TaskResponse {
        val task = taskService.createDraft(
            customerId = principal.userId,
            title = request.title,
            description = request.description,
            budget = request.budget?.toBudget(),
            options = request.options,
        )

        return task.toResponse()
    }

    @PostMapping("/{id}/publish")
    fun publishTask(
        @PathVariable("id") taskId: Long,
        @AuthenticationPrincipal principal: AccountPrincipal,
    ): TaskResponse {
        val task = taskService.publishTask(
            taskId = taskId,
            customerId = principal.userId,
        )

        return task.toResponse()
    }

    @GetMapping
    fun listOpenTasks(
        @RequestParam(name = "q", defaultValue = "") q: String,
        @RequestParam(name = "category", required = false) category: TaskCategory?,
        @RequestParam(name = "pricingType", required = false) pricingType: PricingType?,
        @RequestParam(name = "budget", required = false) budget: BudgetFilter?,
        @RequestParam(name = "after", required = false) after: String?,
        @RequestParam(name = "limit", defaultValue = "20") limit: Int,
    ): TaskFeedResponse = taskService.listFeed(q, category, pricingType, budget, after, limit)

    @GetMapping("/{id}/edit")
    fun getEditableTask(@PathVariable("id") id: Long, @AuthenticationPrincipal principal: AccountPrincipal): TaskResponse =
        taskService.getEditableTask(id, principal.userId).toResponse()

    @GetMapping("/{id}")
    fun getPublishedTask(@PathVariable("id") taskId: Long, @AuthenticationPrincipal principal: AccountPrincipal): TaskDetailsResponse {
        val user = userRepository.findById(principal.userId).orElseThrow { ResponseStatusException(HttpStatus.UNAUTHORIZED) }
        val userId = principal.userId
        val task = taskService.getPublishedTask(taskId, userId)
        return TaskDetailsResponse(
            task = taskService.describeTasks(listOf(task)).single(),
            isOwner = task.customerId == userId,
            applicationState = if (user.role == UserRole.FREELANCER) {
                applicationService.stateForFreelancer(task, userId)
            } else {
                null
            },
            canEdit = task.customerId == userId && taskService.canEdit(task),
            conversationId = conversations.findForTask(taskId, userId),
            hasAgreement = agreements.isParticipant(taskId, userId),
        )
    }

    @GetMapping("/mine")
    fun listMyTasks(@AuthenticationPrincipal principal: AccountPrincipal): List<TaskResponse> =
        taskService.describeTasks(taskService.listCustomerTasks(principal.userId))


    @PatchMapping("/{id}")
    fun updateDraft(
        @PathVariable("id") taskId: Long,
        @AuthenticationPrincipal principal: AccountPrincipal,
        @RequestBody request: UpdateTaskRequest,
    ): TaskResponse {
        val task = taskService.updateDraft(
            taskId = taskId,
            customerId = principal.userId,
            title = request.title,
            description = request.description,
            budget = request.budget?.toBudget(),
            options = request.options,
            expectedVersion = request.expectedVersion,
        )
        return task.toResponse()
    }


    @ExceptionHandler(IllegalArgumentException::class)
    fun handleInvalidDraft(error: IllegalArgumentException): ProblemDetail =
        ProblemDetail.forStatusAndDetail(
            HttpStatus.BAD_REQUEST,
            error.message ?: "Invalid task draft",
        )

    @ExceptionHandler(TaskNotFoundException::class)
    fun handleTaskNotFound(error: TaskNotFoundException): ProblemDetail =
        ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, error.message.orEmpty())

    @ExceptionHandler(TaskPublicationException::class, TaskEditConflictException::class)
    fun handleTaskConflict(error: IllegalStateException): ProblemDetail =
        ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, error.message.orEmpty())
}
