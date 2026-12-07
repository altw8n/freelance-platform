package com.freelanceplatform.backend.account

import jakarta.servlet.http.HttpServletRequest
import jakarta.validation.Valid
import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import java.time.Duration
import java.util.Locale
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import org.springframework.stereotype.Component

data class AccountEmailRequest(
    @field:NotBlank @field:Email @field:Size(max = 255)
    val email: String,
)

data class AccountEmailTokenRequest(
    @field:Pattern(regexp = "[A-Za-z0-9_-]{43}")
    val token: String,
    @field:NotBlank @field:Size(max = 72)
    val password: String,
)

@RestController
@RequestMapping("/api/accounts")
class AccountEmailController(
    private val emailService: AccountEmailService,
    private val delivery: AccountMailDelivery,
    private val limits: AccountEmailRateLimit,
) {
    @PostMapping("/verification/request")
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun requestVerification(@Valid @RequestBody request: AccountEmailRequest, http: HttpServletRequest) =
        requestLink(request.email, http.remoteAddr, AccountEmailPurpose.VERIFY_EMAIL)

    @PostMapping("/password-reset/request")
    @ResponseStatus(HttpStatus.ACCEPTED)
    fun requestReset(@Valid @RequestBody request: AccountEmailRequest, http: HttpServletRequest) =
        requestLink(request.email, http.remoteAddr, AccountEmailPurpose.RESET_PASSWORD)

    @PostMapping("/verification/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun confirmVerification(@Valid @RequestBody request: AccountEmailTokenRequest, http: HttpServletRequest) {
        limits.requireAllowed("confirm:${http.remoteAddr}", 30)
        emailService.verifyEmail(request.token, request.password)
    }

    @PostMapping("/password-reset/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun confirmReset(@Valid @RequestBody request: AccountEmailTokenRequest, http: HttpServletRequest) {
        limits.requireAllowed("confirm:${http.remoteAddr}", 30)
        try {
            emailService.resetPassword(request.token, request.password)
        } catch (_: IllegalArgumentException) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Пароль должен содержать не более 72 байт")
        }
    }

    private fun requestLink(email: String, address: String, purpose: AccountEmailPurpose) {
        limits.requireAllowed("send:$address", 12)
        // Keep the response identical whether the address exists or mail for it is throttled.
        if (limits.allow("$purpose:${email.trim().lowercase(Locale.ROOT)}", 3)) {
            delivery.sendLink(email, purpose)
        }
    }
}

@Component
class AccountEmailRateLimit {
    private val windowMillis = Duration.ofMinutes(15).toMillis()
    private val counts = mutableMapOf<String, Int>()
    private var window = 0L

    @Synchronized
    fun allow(key: String, limit: Int): Boolean {
        val currentWindow = System.currentTimeMillis() / windowMillis
        if (window != currentWindow) {
            counts.clear()
            window = currentWindow
        }
        val count = counts[key] ?: 0
        if (count >= limit || (count == 0 && counts.size >= 10_000)) return false
        counts[key] = count + 1
        return true
    }

    fun requireAllowed(key: String, limit: Int) {
        if (!allow(key, limit)) {
            throw ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Слишком много попыток. Попробуйте позже")
        }
    }
}
