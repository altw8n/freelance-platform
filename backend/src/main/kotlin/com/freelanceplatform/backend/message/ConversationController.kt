package com.freelanceplatform.backend.message

import com.freelanceplatform.backend.account.UserRepository
import java.security.Principal
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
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
class ConversationController(private val service: ConversationService, private val users: UserRepository) {
    @PutMapping("/tasks/{taskId}/applications/{applicationId}/conversation")
    fun open(@PathVariable taskId: Long, @PathVariable applicationId: Long, principal: Principal): ConversationLink =
        service.open(taskId, applicationId, userId(principal))

    @GetMapping("/conversations")
    fun list(principal: Principal): List<ConversationResponse> = service.list(userId(principal))

    @GetMapping("/conversations/{id}")
    fun detail(@PathVariable id: Long, principal: Principal): ConversationResponse =
        service.detail(id, userId(principal))

    @GetMapping("/conversations/{id}/messages")
    fun history(
        @PathVariable id: Long,
        @RequestParam(required = false) before: Long?,
        @RequestParam(required = false) after: Long?,
        @RequestParam(defaultValue = "30") limit: Int,
        principal: Principal,
    ): MessagePage = service.history(id, userId(principal), before, after, limit)

    @PostMapping("/conversations/{id}/messages")
    fun send(@PathVariable id: Long, @RequestBody message: SendMessageRequest, principal: Principal): MessageResponse =
        service.send(id, userId(principal), message)

    @ExceptionHandler(ResponseStatusException::class)
    fun handleError(error: ResponseStatusException): ProblemDetail = error.body

    @ExceptionHandler(MessageRateLimitException::class)
    internal fun handleRateLimit(error: MessageRateLimitException): ResponseEntity<ProblemDetail> =
        ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
            .header(HttpHeaders.RETRY_AFTER, error.retryAfterSeconds.toString())
            .body(ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS, "Слишком много сообщений. Попробуйте чуть позже."))

    private fun userId(principal: Principal): Long =
        users.findByEmail(principal.name)?.id ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED)
}
