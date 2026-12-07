package com.freelanceplatform.backend.account

import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service

data class RegistratedUser(
    val id: Long,
    val email: String,
    val role: UserRole
) {}


@Service
class RegistrationService(
    private val userRepository: UserRepository,
    private val passwordEncoder: PasswordEncoder
) {
    fun registration(email: String, password: String, userRole: UserRole) : RegistratedUser {
        val regEmail = email.trim()
        require(regEmail.isNotBlank() && regEmail.length <= 255) {"Email is required and must be at most 255 characters"}
        validateAccountPassword(password)
        if (userRepository.existsByEmail(regEmail)) {throw EmailAlreadyRegisteredException() }
        val passwordHash = checkNotNull(passwordEncoder.encode(password)) {"Password encoder returned no hash"}
        val user = userRepository.save(
            User(
                email = regEmail,
                passwordHash = passwordHash,
                role = userRole
            )
        )
        return RegistratedUser(
            id = checkNotNull(user.id),
            email = user.email,
            role = user.role
        )
    }
}

internal fun validateAccountPassword(password: String) {
    require(password.isNotBlank()) { "Password is required" }
    require(password.encodeToByteArray().size <= 72) { "Password must be at most 72 bytes" }
}
