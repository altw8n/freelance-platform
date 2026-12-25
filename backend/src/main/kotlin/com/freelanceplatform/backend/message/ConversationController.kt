package com.freelanceplatform.backend.message

import com.freelanceplatform.backend.account.AccountPrincipal
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException

@RestController
@RequestMapping("/api")
class ConversationController(private val service: ConversationService) {
    @PutMapping("/tasks/{taskId}/applications/{applicationId}/conversation")
    fun open(@PathVariable taskId: Long, @PathVariable applicationId: Long, @AuthenticationPrincipal principal: AccountPrincipal): ConversationLink =
        service.open(taskId, applicationId, principal.userId)

    @GetMapping("/conversations")
    fun list(@AuthenticationPrincipal principal: AccountPrincipal): List<ConversationResponse> = service.list(principal.userId)

    @GetMapping("/conversations/{id}")
    fun detail(@PathVariable id: Long, @AuthenticationPrincipal principal: AccountPrincipal): ConversationResponse =
        service.detail(id, principal.userId)

    @GetMapping("/conversations/{id}/messages")
    fun history(
        @PathVariable id: Long,
        @RequestParam(required = false) before: Long?,
        @RequestParam(required = false) after: Long?,
        @RequestParam(defaultValue = "30") limit: Int,
        @AuthenticationPrincipal principal: AccountPrincipal,
    ): MessagePage = service.history(id, principal.userId, before, after, limit)

    @PostMapping("/conversations/{id}/messages")
    fun send(@PathVariable id: Long, @RequestBody message: SendMessageRequest, @AuthenticationPrincipal principal: AccountPrincipal): MessageResponse =
        service.send(id, principal.userId, message)

    @ExceptionHandler(ResponseStatusException::class)
    fun handleError(error: ResponseStatusException): ProblemDetail = error.body

    @ExceptionHandler(MessageRateLimitException::class)
    internal fun handleRateLimit(error: MessageRateLimitException): ResponseEntity<ProblemDetail> =
        ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
            .header(HttpHeaders.RETRY_AFTER, error.retryAfterSeconds.toString())
            .body(ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, "Слишком много сообщений. Попробуйте чуть позже."))

}
