package com.freelanceplatform.backend.account

import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.core.userdetails.User as SecurityUser
import org.springframework.web.filter.OncePerRequestFilter

class AccountPrincipal(user: User, verificationRequired: Boolean) : SecurityUser(
    user.email, user.passwordHash, !verificationRequired || user.emailVerifiedAt != null, true, true, true,
    listOf(SimpleGrantedAuthority("ROLE_${user.role.name}")),
) {
    val userId: Long = checkNotNull(user.id)
    val credentialVersion: Long = user.credentialVersion
}

class AccountSessionFilter(private val users: UserRepository) : OncePerRequestFilter() {
    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain,
    ) {
        val principal = SecurityContextHolder.getContext().authentication?.principal
        if (principal is SecurityUser && (
                principal !is AccountPrincipal ||
                    !users.existsByIdAndCredentialVersion(principal.userId, principal.credentialVersion)
                )
        ) {
            SecurityContextHolder.clearContext()
            request.getSession(false)?.invalidate()
        }
        chain.doFilter(request, response)
    }
}
