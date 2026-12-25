package com.freelanceplatform.backend.account

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query

@Entity
@Table(name = "account_email_tokens")
class AccountEmailToken(
    @field:Id
    @field:Column(name = "token_hash") val tokenHash: String,
    @field:Column(name = "user_id", nullable = false) val userId: Long,
    @field:Enumerated(EnumType.STRING)
    @field:Column(nullable = false) val purpose: AccountEmailPurpose,
    @field:Column(name = "expires_at", nullable = false) val expiresAt: Instant,
)

interface AccountEmailTokenRepository : JpaRepository<AccountEmailToken, String> {
    fun findByTokenHashAndPurpose(tokenHash: String, purpose: AccountEmailPurpose): AccountEmailToken?

    @Modifying(flushAutomatically = true)
    @Query("delete from AccountEmailToken t where t.userId = :userId and t.expiresAt <= :now")
    fun deleteExpired(userId: Long, now: Instant): Int

    @Modifying(flushAutomatically = true)
    @Query("delete from AccountEmailToken t where t.tokenHash = :hash and t.expiresAt > :now")
    fun consume(hash: String, now: Instant): Int

    @Modifying(flushAutomatically = true)
    @Query("delete from AccountEmailToken t where t.userId = :userId and t.purpose = :purpose")
    fun deleteForPurpose(userId: Long, purpose: AccountEmailPurpose): Int
}
