package com.freelanceplatform.backend.account

import jakarta.validation.Valid
import jakarta.servlet.http.HttpServletRequest
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.http.ProblemDetail
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController


@RestController
@RequestMapping("/api/accounts")
class AccountController(
    private val registrationService: RegistrationService,
    private val accountMail: AccountMailDelivery,
    private val limits: AccountEmailRateLimit,
    @param:Value("\${app.accounts.email-verification-required}") private val verificationRequired: Boolean,
) {
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    fun register(@Valid @RequestBody request: RegisterRequest, http: HttpServletRequest): RegistrationResponse {
        limits.requireAllowed("register:${http.remoteAddr}", 12)
        val user = registrationService.registration(request.email, request.password, request.role)
        if (verificationRequired) {
            accountMail.sendLink(user.email, AccountEmailPurpose.VERIFY_EMAIL)
        }
        return RegistrationResponse(user.id, user.email, user.role, verificationRequired)
    }

    @ExceptionHandler(EmailAlreadyRegisteredException::class)
    fun handleDuplicateEmail(error: EmailAlreadyRegisteredException): ProblemDetail =
        ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, error.message.orEmpty())

    @ExceptionHandler(IllegalArgumentException::class)
    fun handleInvalidInput(error: IllegalArgumentException): ProblemDetail =
        ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, error.message.orEmpty())
}

data class RegistrationResponse(
    val id: Long,
    val email: String,
    val role: UserRole,
    val emailVerificationRequired: Boolean,
)
