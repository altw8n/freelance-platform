package com.freelanceplatform.backend.account

import jakarta.persistence.LockModeType
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock

interface UserRepository : JpaRepository<User, Long>{
    fun existsByEmail(email: String): Boolean
    fun findByEmail(email: String): User?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    fun findLockedById(id: Long): User?

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    fun findLockedByEmail(email: String): User?

    fun existsByIdAndCredentialVersion(id: Long, credentialVersion: Long): Boolean
}
