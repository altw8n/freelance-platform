package com.freelanceplatform.backend.order

import com.freelanceplatform.backend.account.AccountPrincipal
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
@RequestMapping("/api/tasks/{taskId}")
class OrderController(private val service: OrderService) {
    @GetMapping("/workflow")
    fun workflow(@PathVariable taskId: Long, @AuthenticationPrincipal principal: AccountPrincipal): OrderWorkflow =
        service.workflow(taskId, principal.userId)

    @PostMapping("/submissions")
    fun submit(@PathVariable taskId: Long, @RequestBody request: SubmitResultRequest, @AuthenticationPrincipal principal: AccountPrincipal): OrderActionId =
        service.submit(taskId, principal.userId, request)

    @PutMapping("/submissions/{submissionId}/review")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun review(
        @PathVariable taskId: Long, @PathVariable submissionId: Long, @RequestBody request: ReviewResultRequest, @AuthenticationPrincipal principal: AccountPrincipal,
    ) = service.review(taskId, submissionId, principal.userId, request)

    @PutMapping("/cancellation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun cancelTask(@PathVariable taskId: Long, @RequestBody request: CancelTaskRequest, @AuthenticationPrincipal principal: AccountPrincipal) =
        service.cancelEarly(taskId, principal.userId, request)

    @PostMapping("/cancellation-requests")
    fun requestCancellation(
        @PathVariable taskId: Long, @RequestBody request: RequestCancellation, @AuthenticationPrincipal principal: AccountPrincipal,
    ): OrderActionId = service.requestCancellation(taskId, principal.userId, request)

    @PutMapping("/cancellation-requests/{cancellationId}/decision")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun decideCancellation(
        @PathVariable taskId: Long, @PathVariable cancellationId: Long,
        @RequestBody request: DecideCancellationRequest, @AuthenticationPrincipal principal: AccountPrincipal,
    ) = service.decideCancellation(taskId, cancellationId, principal.userId, request.action)

    @ExceptionHandler(ResponseStatusException::class)
    fun handleError(error: ResponseStatusException): ProblemDetail = error.body

}
