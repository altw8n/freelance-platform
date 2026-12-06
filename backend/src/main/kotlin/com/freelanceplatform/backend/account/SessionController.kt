package com.freelanceplatform.backend.account

import java.security.Principal
import org.springframework.http.HttpStatus
import org.springframework.security.web.csrf.CsrfToken
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException

@RestController
@RequestMapping("/api/accounts")
class SessionController(
    private val userRepository: UserRepository,
) {
    @GetMapping("/me")
    fun me(principal: Principal): RegistratedUser {
        val user = userRepository.findByEmail(principal.name) ?: throw ResponseStatusException(HttpStatus.UNAUTHORIZED)

        return RegistratedUser(
            id = checkNotNull(user.id),
            email = user.email,
            role = user.role,
        )
    }

    @GetMapping("/csrf")
    fun csrf(token: CsrfToken): CsrfToken = token
}