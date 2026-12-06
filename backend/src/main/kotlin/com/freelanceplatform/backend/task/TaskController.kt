package com.freelanceplatform.backend.task

import com.freelanceplatform.backend.account.UserRepository
import java.security.Principal
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.web.bind.annotation.ExceptionHandler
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
) {
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    fun createDraft(
        principal: Principal,
        @RequestBody request: CreateTaskRequest,
    ): TaskResponse {
        val customer = userRepository.findByEmail(principal.name) ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED)

        val task = taskService.createDraft(
            customerId = checkNotNull(customer.id),
            title = request.title,
            description = request.description,
        )

        return TaskResponse(
            id = checkNotNull(task.id),
            title = task.title,
            description = task.description,
            status = task.status,
        )
    }

    @ExceptionHandler(IllegalArgumentException::class)
    fun handleInvalidDraft(error: IllegalArgumentException): ProblemDetail =
        ProblemDetail.forStatusAndDetail(
            HttpStatus.BAD_REQUEST,
            error.message ?: "Invalid task draft",
        )
}