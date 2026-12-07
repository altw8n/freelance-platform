package com.freelanceplatform.backend.agreement

import com.freelanceplatform.backend.account.UserRepository
import java.security.Principal
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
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
class AgreementController(private val service: AgreementService, private val users: UserRepository) {
    @GetMapping
    fun list(@PathVariable taskId: Long, principal: Principal): AgreementList =
        service.list(taskId, userId(principal))

    @GetMapping("/{attemptId}")
    fun detail(@PathVariable taskId: Long, @PathVariable attemptId: Long, principal: Principal): AgreementDetails =
        service.detail(taskId, attemptId, userId(principal))

    @PostMapping("/{attemptId}/versions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun propose(
        @PathVariable taskId: Long, @PathVariable attemptId: Long,
        @RequestBody request: ProposeTermsRequest, principal: Principal,
    ) = service.propose(taskId, attemptId, userId(principal), request)

    @PutMapping("/{attemptId}/versions/{versionId}/acceptance")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun accept(
        @PathVariable taskId: Long, @PathVariable attemptId: Long, @PathVariable versionId: Long, principal: Principal,
    ) = service.accept(taskId, attemptId, versionId, userId(principal))

    @DeleteMapping("/{attemptId}/versions/{versionId}/acceptance")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun revoke(
        @PathVariable taskId: Long, @PathVariable attemptId: Long, @PathVariable versionId: Long, principal: Principal,
    ) = service.revoke(taskId, attemptId, versionId, userId(principal))

    @PostMapping("/{attemptId}/refusal")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun refuse(
        @PathVariable taskId: Long, @PathVariable attemptId: Long,
        @RequestBody request: RefuseAgreementRequest, principal: Principal,
    ) = service.refuse(taskId, attemptId, userId(principal), request)

    @ExceptionHandler(ResponseStatusException::class)
    fun handleError(error: ResponseStatusException): ProblemDetail = error.body

    private fun userId(principal: Principal): Long =
        users.findByEmail(principal.name)?.id ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED)
}
