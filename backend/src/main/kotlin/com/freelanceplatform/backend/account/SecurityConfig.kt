package com.freelanceplatform.backend.account

import jakarta.servlet.DispatcherType
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.security.authentication.dao.DaoAuthenticationProvider
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity
import org.springframework.security.core.userdetails.UserDetailsService
import org.springframework.security.core.userdetails.UsernameNotFoundException
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.HttpStatusEntryPoint
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler
import org.springframework.security.web.csrf.CsrfFilter

@Configuration
@EnableWebSecurity
class SecurityConfig(
    @param:Value("\${app.accounts.email-verification-required}") private val verificationRequired: Boolean,
) {
    @Bean
    fun securityFilterChain(
        http: HttpSecurity,
        userRepository: UserRepository,
        passwordEncoder: PasswordEncoder,
    ): SecurityFilterChain {
        val users = UserDetailsService { email ->
            val user = userRepository.findByEmail(email)
                ?: throw UsernameNotFoundException("Invalid credentials")

            AccountPrincipal(user, verificationRequired)
        }

        val provider = DaoAuthenticationProvider(users)
        provider.setPasswordEncoder(passwordEncoder)

        http
            .authenticationProvider(provider)
            .addFilterBefore(AccountSessionFilter(userRepository), CsrfFilter::class.java)
            .authorizeHttpRequests { requests ->
                requests
                    .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                    .requestMatchers(HttpMethod.GET, "/api/accounts/csrf").permitAll()
                    .requestMatchers(HttpMethod.POST, "/api/accounts/register", "/api/accounts/login").permitAll()
                    .requestMatchers(
                        HttpMethod.POST,
                        "/api/accounts/verification/request",
                        "/api/accounts/verification/confirm",
                        "/api/accounts/password-reset/request",
                        "/api/accounts/password-reset/confirm",
                    ).permitAll()
                    .requestMatchers(HttpMethod.POST, "/api/tasks", "/api/tasks/{id}/publish").hasRole("CUSTOMER")
                    .requestMatchers(HttpMethod.POST, "/api/ai/**").hasRole("CUSTOMER")
                    .requestMatchers(HttpMethod.POST, "/api/tasks/{id}/review").hasRole("CUSTOMER")
                    .requestMatchers(HttpMethod.PATCH, "/api/tasks/{id}").hasRole("CUSTOMER")
                    .requestMatchers(HttpMethod.GET, "/api/tasks/mine").hasRole("CUSTOMER")
                    .requestMatchers(HttpMethod.GET, "/api/tasks/{id}/edit").hasRole("CUSTOMER")
                    .requestMatchers(HttpMethod.POST, "/api/tasks/{taskId}/applications").hasRole("FREELANCER")
                    .requestMatchers(HttpMethod.GET, "/api/tasks/{taskId}/applications").hasRole("CUSTOMER")
                    .requestMatchers(HttpMethod.PUT, "/api/tasks/{taskId}/applications/{applicationId}/selection").hasRole("CUSTOMER")
                    .requestMatchers(HttpMethod.PUT, "/api/tasks/{taskId}/applications/{applicationId}/conversation").hasRole("CUSTOMER")
                    .requestMatchers(HttpMethod.PUT, "/api/tasks/{taskId}/applications/{applicationId}/withdrawal").hasRole("FREELANCER")
                    .requestMatchers(HttpMethod.GET, "/api/applications/mine", "/api/orders/mine").hasRole("FREELANCER")
                    .requestMatchers(HttpMethod.GET, "/api/freelancer-profiles/me").hasRole("FREELANCER")
                    .requestMatchers(HttpMethod.PUT, "/api/freelancer-profiles/me").hasRole("FREELANCER")
                    .requestMatchers("/api/freelancer-profiles/me/projects", "/api/freelancer-profiles/me/projects/{id}").hasRole("FREELANCER")
                    .anyRequest().authenticated()
            }
            .exceptionHandling { errors ->
                errors.authenticationEntryPoint(HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED))
            }
            .formLogin { login ->
                login
                    .loginProcessingUrl("/api/accounts/login")
                    .usernameParameter("email")
                    .successHandler { _, response, _ -> response.status = HttpStatus.NO_CONTENT.value() }
                    .failureHandler { _, response, _ -> response.status = HttpStatus.UNAUTHORIZED.value() }
            }
            .logout { logout ->
                logout
                    .logoutUrl("/api/accounts/logout")
                    .deleteCookies("JSESSIONID")
                    .logoutSuccessHandler(HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT))
            }

        return http.build()
    }
}
