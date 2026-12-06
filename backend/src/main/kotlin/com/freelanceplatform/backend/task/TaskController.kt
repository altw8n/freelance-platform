package com.freelanceplatform.backend.task

import com.freelanceplatform.backend.account.UserRepository
import com.freelanceplatform.backend.account.UserRole
import com.freelanceplatform.backend.application.TaskApplicationService
import java.security.Principal
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException

@RestController
@RequestMapping("/api/tasks")
class TaskController(
    private val taskService: TaskService,
    private val userRepository: UserRepository,
    private val applicationService: TaskApplicationService,
) {
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun createDraft(
        principal: Principal,
        @RequestBody request: CreateTaskRequest,
    ): TaskResponse {
        val task = taskService.createDraft(
            customerId = currentUserId(principal),
            title = request.title,
            description = request.description,
            budget = request.budget?.toBudget(),
        )

        return toResponse(task)
    }

    @PostMapping("/{id}/publish")
    fun publishTask(
        @PathVariable("id") taskId: Long,
        principal: Principal,
    ): TaskResponse {
        val task = taskService.publishTask(
            taskId = taskId,
            customerId = currentUserId(principal),
        )

        return toResponse(task)
    }

    @GetMapping
    fun listPublishedTasks(): List<TaskResponse> =
        taskService.listPublishedTasks().map(::toResponse)

    @GetMapping("/{id}")
    fun getPublishedTask(@PathVariable("id") taskId: Long, principal: Principal): TaskDetailsResponse {
        val task = taskService.getPublishedTask(taskId)
        val user = userRepository.findByEmail(principal.name)
            ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED)
        val userId = checkNotNull(user.id)
        return TaskDetailsResponse(
            task = toResponse(task),
            isOwner = task.customerId == userId,
            applicationState = if (user.role == UserRole.FREELANCER) {
                applicationService.stateForFreelancer(taskId, userId)
            } else {
                null
            },
        )
    }

    @GetMapping("/mine")
    fun listMyTasks(principal: Principal): List<TaskResponse> =
        taskService.listCustomerTasks(currentUserId(principal)).map(::toResponse)

    private fun currentUserId(principal: Principal): Long {
        val user = userRepository.findByEmail(principal.name)
            ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED)
        return checkNotNull(user.id)
    }

    private fun toResponse(task: Task): TaskResponse =
        TaskResponse(
            id = checkNotNull(task.id),
            title = task.title,
            description = task.description,
            status = task.status,
            budget = TaskBudget(task.budgetType, task.budgetAmount),
        )

    @PatchMapping("/{id}")
    fun updateDraft(
        @PathVariable("id") taskId: Long,
        principal: Principal,
        @RequestBody request: UpdateTaskRequest,
    ): TaskResponse {
        val task = taskService.updateDraft(
            taskId = taskId,
            customerId = currentUserId(principal),
            title = request.title,
            description = request.description,
            budget = request.budget?.toBudget(),
        )
        return toResponse(task)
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
