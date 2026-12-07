package com.freelanceplatform.backend.account

import java.security.MessageDigest
import java.security.SecureRandom
import java.sql.Timestamp
import java.time.Duration
import java.time.Instant
import java.util.Base64
import java.util.HexFormat
import org.springframework.http.HttpStatus
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import kotlin.jvm.optionals.getOrNull

enum class AccountEmailPurpose(val lifetime: Duration, val path: String, val subject: String) {
    VERIFY_EMAIL(Duration.ofHours(24), "/verify-email", "Подтвердите электронную почту"),
    RESET_PASSWORD(Duration.ofMinutes(30), "/reset-password", "Сброс пароля"),
}

@Service
class AccountEmailService(
    private val users: UserRepository,
    private val jdbc: JdbcClient,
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
        jdbc.sql("DELETE FROM account_email_tokens WHERE user_id = :user AND expires_at <= :now")
            .param("user", userId)
            .param("now", Timestamp.from(now))
            .update()
        jdbc.sql(
            """
            INSERT INTO account_email_tokens (token_hash, user_id, purpose, expires_at)
            VALUES (:hash, :user, :purpose, :expires)
            """.trimIndent(),
        )
            .param("hash", hash(token))
            .param("user", userId)
            .param("purpose", purpose.name)
            .param("expires", Timestamp.from(now.plus(purpose.lifetime)))
            .update()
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
        val userId = jdbc.sql("SELECT user_id FROM account_email_tokens WHERE token_hash = :hash AND purpose = :purpose")
            .param("hash", tokenHash)
            .param("purpose", purpose.name)
            .query(Long::class.javaObjectType)
            .optional()
            .getOrNull() ?: invalidLink()
        val user = users.findLockedById(userId) ?: invalidLink()
        // All operations for this account lock the user first. Recheck the token after taking the lock.
        val consumed = jdbc.sql(
            "DELETE FROM account_email_tokens WHERE token_hash = :hash AND expires_at > :now",
        )
            .param("hash", tokenHash)
            .param("now", Timestamp.from(Instant.now()))
            .update()
        if (consumed != 1) invalidLink()
        apply(user)
        jdbc.sql("DELETE FROM account_email_tokens WHERE user_id = :user AND purpose = :purpose")
            .param("user", userId)
            .param("purpose", purpose.name)
            .update()
    }

    private fun hash(token: String): String =
        HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.UTF_8)))

    private fun invalidLink(): Nothing =
        throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Ссылка недействительна или устарела")
}
