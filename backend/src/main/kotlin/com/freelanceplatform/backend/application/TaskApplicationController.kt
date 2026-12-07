package com.freelanceplatform.backend.application

import com.freelanceplatform.backend.account.UserRepository
import jakarta.validation.Valid
import java.security.Principal
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException

@RestController
@RequestMapping("/api")
class TaskApplicationController(
    private val service: TaskApplicationService,
    private val users: UserRepository,
) {
    @PostMapping("/tasks/{taskId}/applications")
    @ResponseStatus(HttpStatus.CREATED)
    fun create(
        @PathVariable("taskId") taskId: Long,
        principal: Principal,
        @Valid @RequestBody request: CreateTaskApplicationRequest,
    ) {
        service.create(taskId, currentUserId(principal), request)
    }

    @GetMapping("/tasks/{taskId}/applications")
    fun list(
        @PathVariable("taskId") taskId: Long,
        principal: Principal,
    ): List<TaskApplicationResponse> =
        service.listForCustomer(taskId, currentUserId(principal))

    @PutMapping("/tasks/{taskId}/applications/{applicationId}/selection")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun select(
        @PathVariable("taskId") taskId: Long,
        @PathVariable("applicationId") applicationId: Long,
        principal: Principal,
    ) {
        service.select(taskId, applicationId, currentUserId(principal))
    }

    @PutMapping("/tasks/{taskId}/applications/{applicationId}/withdrawal")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun withdraw(
        @PathVariable taskId: Long,
        @PathVariable applicationId: Long,
        principal: Principal,
    ) {
        service.withdraw(taskId, applicationId, currentUserId(principal))
    }

    @GetMapping("/applications/mine")
    fun mine(principal: Principal): List<MyTaskApplicationResponse> =
        service.listMine(currentUserId(principal), selectedOnly = false)

    @GetMapping("/orders/mine")
    fun orders(principal: Principal): List<MyTaskApplicationResponse> =
        service.listMine(currentUserId(principal), selectedOnly = true)

    @ExceptionHandler(ResponseStatusException::class)
    fun handleError(error: ResponseStatusException): ProblemDetail =
        error.body

    private fun currentUserId(principal: Principal): Long =
        users.findByEmail(principal.name)?.id
            ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED)
}
