package com.freelanceplatform.backend.account

import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.HexFormat
import org.springframework.http.HttpStatus
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException

enum class AccountEmailPurpose(val lifetime: Duration, val path: String, val subject: String) {
    VERIFY_EMAIL(Duration.ofHours(24), "/verify-email", "Подтвердите электронную почту"),
    RESET_PASSWORD(Duration.ofMinutes(30), "/reset-password", "Сброс пароля"),
}

@Service
class AccountEmailService(
    private val users: UserRepository,
    private val tokens: AccountEmailTokenRepository,
    private val passwords: PasswordEncoder,
) {
    private val random = SecureRandom()

    @Transactional
    fun issue(email: String, purpose: AccountEmailPurpose): String? {
        val user = users.findLockedByEmail(email.trim()) ?: return null
        val userId = checkNotNull(user.id)
        if (purpose == AccountEmailPurpose.VERIFY_EMAIL && user.emailVerifiedAt != null) return null

        val now = Instant.now()
        val token = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also(random::nextBytes))
        tokens.deleteExpired(userId, now)
        tokens.save(AccountEmailToken(hash(token), userId, purpose, now.plus(purpose.lifetime)))
        return token
    }

    @Transactional
    fun verifyEmail(token: String, password: String) {
        withToken(token, AccountEmailPurpose.VERIFY_EMAIL) { user ->
            if (password.encodeToByteArray().size > 72 || !passwords.matches(password, user.passwordHash)) {
                throw ResponseStatusException(HttpStatus.FORBIDDEN, "Неверный пароль")
            }
            user.verifyEmail(Instant.now())
        }
    }

    @Transactional
    fun resetPassword(token: String, password: String) {
        validateAccountPassword(password)
        withToken(token, AccountEmailPurpose.RESET_PASSWORD) { user ->
            user.replacePassword(checkNotNull(passwords.encode(password)))
        }
    }

    private fun withToken(token: String, purpose: AccountEmailPurpose, apply: (User) -> Unit) {
        val tokenHash = hash(token)
        val userId = tokens.findByTokenHashAndPurpose(tokenHash, purpose)?.userId ?: invalidLink()
        val user = users.findLockedById(userId) ?: invalidLink()
        // All operations for this account lock the user first. Recheck the token after taking the lock.
        val consumed = tokens.consume(tokenHash, Instant.now())
        if (consumed != 1) invalidLink()
        apply(user)
        tokens.deleteForPurpose(userId, purpose)
    }

    private fun hash(token: String): String =
        HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.UTF_8)))

    private fun invalidLink(): Nothing =
        throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Ссылка недействительна или устарела")
}
