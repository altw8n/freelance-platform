package com.freelanceplatform.backend.agreement

import com.freelanceplatform.backend.account.AccountPrincipal
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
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
@RequestMapping("/api/tasks/{taskId}/agreements")
class AgreementController(private val service: AgreementService) {
    @GetMapping
    fun list(@PathVariable taskId: Long, @AuthenticationPrincipal principal: AccountPrincipal): AgreementList =
        service.list(taskId, principal.userId)

    @GetMapping("/{attemptId}")
    fun detail(@PathVariable taskId: Long, @PathVariable attemptId: Long, @AuthenticationPrincipal principal: AccountPrincipal): AgreementDetails =
        service.detail(taskId, attemptId, principal.userId)

    @PostMapping("/{attemptId}/versions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun propose(
        @PathVariable taskId: Long, @PathVariable attemptId: Long,
        @RequestBody request: ProposeTermsRequest, @AuthenticationPrincipal principal: AccountPrincipal,
    ) = service.propose(taskId, attemptId, principal.userId, request)

    @PutMapping("/{attemptId}/versions/{versionId}/acceptance")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun accept(
        @PathVariable taskId: Long, @PathVariable attemptId: Long, @PathVariable versionId: Long, @AuthenticationPrincipal principal: AccountPrincipal,
    ) = service.accept(taskId, attemptId, versionId, principal.userId)

    @DeleteMapping("/{attemptId}/versions/{versionId}/acceptance")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun revoke(
        @PathVariable taskId: Long, @PathVariable attemptId: Long, @PathVariable versionId: Long, @AuthenticationPrincipal principal: AccountPrincipal,
    ) = service.revoke(taskId, attemptId, versionId, principal.userId)

    @PostMapping("/{attemptId}/refusal")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun refuse(
        @PathVariable taskId: Long, @PathVariable attemptId: Long,
        @RequestBody request: RefuseAgreementRequest, @AuthenticationPrincipal principal: AccountPrincipal,
    ) = service.refuse(taskId, attemptId, principal.userId, request)

    @ExceptionHandler(ResponseStatusException::class)
    fun handleError(error: ResponseStatusException): ProblemDetail = error.body

}
