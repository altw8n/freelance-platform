package com.freelanceplatform.backend.account

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant

@Entity
@Table(name = "users")
class User (
    @field:Column(nullable = false)
    var email: String,

    @field:Column(name = "password_hash", nullable = false)
    var passwordHash : String,
    role: UserRole
){
    @field:Id
    @field:GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null
        protected set

    @field:Enumerated(EnumType.STRING)
    @field:Column(nullable = false)
    var role: UserRole = role
        protected set

    @field:Column(name = "email_verified_at")
    var emailVerifiedAt: Instant? = null
        protected set

    @field:Column(name = "credential_version", nullable = false)
    var credentialVersion: Long = 0
        protected set

    fun verifyEmail(now: Instant) {
        emailVerifiedAt = now
    }

    fun replacePassword(hash: String) {
        passwordHash = hash
        credentialVersion++
    }
}
