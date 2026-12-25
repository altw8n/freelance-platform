package com.freelanceplatform.backend.account

import com.freelanceplatform.backend.report.ReportRepository
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.web.csrf.CsrfToken
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException

@RestController
@RequestMapping("/api/accounts")
class SessionController(
    private val userRepository: UserRepository,
    private val operators: ReportRepository,
) {
    @GetMapping("/me")
    fun me(@AuthenticationPrincipal principal: AccountPrincipal): SessionUser {
        val user = userRepository.findById(principal.userId).orElseThrow { ResponseStatusException(HttpStatus.UNAUTHORIZED) }

        val id = principal.userId
        return SessionUser(
            id = id,
            email = user.email,
            role = user.role,
            isOperator = operators.isOperator(id),
        )
    }

    @GetMapping("/csrf")
    fun csrf(token: CsrfToken): CsrfToken = token
}

data class SessionUser(val id: Long, val email: String, val role: UserRole, val isOperator: Boolean)
