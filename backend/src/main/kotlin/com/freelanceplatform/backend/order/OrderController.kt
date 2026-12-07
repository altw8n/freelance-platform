package com.freelanceplatform.backend.order

import com.freelanceplatform.backend.account.UserRepository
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
@RequestMapping("/api/tasks/{taskId}")
class OrderController(private val service: OrderService, private val users: UserRepository) {
    @GetMapping("/workflow")
    fun workflow(@PathVariable taskId: Long, principal: Principal): OrderWorkflow =
        service.workflow(taskId, userId(principal))

    @PostMapping("/submissions")
    fun submit(@PathVariable taskId: Long, @RequestBody request: SubmitResultRequest, principal: Principal): OrderActionId =
        service.submit(taskId, userId(principal), request)

    @PutMapping("/submissions/{submissionId}/review")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun review(
        @PathVariable taskId: Long, @PathVariable submissionId: Long, @RequestBody request: ReviewResultRequest, principal: Principal,
    ) = service.review(taskId, submissionId, userId(principal), request)

    @PutMapping("/cancellation")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun cancelTask(@PathVariable taskId: Long, @RequestBody request: CancelTaskRequest, principal: Principal) =
        service.cancelEarly(taskId, userId(principal), request)

    @PostMapping("/cancellation-requests")
    fun requestCancellation(
        @PathVariable taskId: Long, @RequestBody request: RequestCancellation, principal: Principal,
    ): OrderActionId = service.requestCancellation(taskId, userId(principal), request)

    @PutMapping("/cancellation-requests/{cancellationId}/decision")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun decideCancellation(
        @PathVariable taskId: Long, @PathVariable cancellationId: Long,
        @RequestBody request: DecideCancellationRequest, principal: Principal,
    ) = service.decideCancellation(taskId, cancellationId, userId(principal), request.action)

    @ExceptionHandler(ResponseStatusException::class)
    fun handleError(error: ResponseStatusException): ProblemDetail = error.body

    private fun userId(principal: Principal): Long =
        users.findByEmail(principal.name)?.id ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED)
}
