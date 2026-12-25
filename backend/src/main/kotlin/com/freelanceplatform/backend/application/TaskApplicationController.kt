package com.freelanceplatform.backend.application

import com.freelanceplatform.backend.account.AccountPrincipal
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.security.core.annotation.AuthenticationPrincipal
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
) {
    @PostMapping("/tasks/{taskId}/applications")
    @ResponseStatus(HttpStatus.CREATED)
    fun create(
        @PathVariable("taskId") taskId: Long,
        @AuthenticationPrincipal principal: AccountPrincipal,
        @Valid @RequestBody request: CreateTaskApplicationRequest,
    ) {
        service.create(taskId, principal.userId, request)
    }

    @GetMapping("/tasks/{taskId}/applications")
    fun list(
        @PathVariable("taskId") taskId: Long,
        @AuthenticationPrincipal principal: AccountPrincipal,
    ): List<TaskApplicationResponse> =
        service.listForCustomer(taskId, principal.userId)

    @PutMapping("/tasks/{taskId}/applications/{applicationId}/selection")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun select(
        @PathVariable("taskId") taskId: Long,
        @PathVariable("applicationId") applicationId: Long,
        @AuthenticationPrincipal principal: AccountPrincipal,
    ) {
        service.select(taskId, applicationId, principal.userId)
    }

    @PutMapping("/tasks/{taskId}/applications/{applicationId}/withdrawal")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun withdraw(
        @PathVariable taskId: Long,
        @PathVariable applicationId: Long,
        @AuthenticationPrincipal principal: AccountPrincipal,
    ) {
        service.withdraw(taskId, applicationId, principal.userId)
    }

    @GetMapping("/applications/mine")
    fun mine(@AuthenticationPrincipal principal: AccountPrincipal): List<MyTaskApplicationResponse> =
        service.listMine(principal.userId, selectedOnly = false)

    @GetMapping("/orders/mine")
    fun orders(@AuthenticationPrincipal principal: AccountPrincipal): List<MyTaskApplicationResponse> =
        service.listMine(principal.userId, selectedOnly = true)

    @ExceptionHandler(ResponseStatusException::class)
    fun handleError(error: ResponseStatusException): ProblemDetail =
        error.body

}
