package com.freelanceplatform.backend.task

import com.freelanceplatform.backend.PostgresTestConfiguration
import com.freelanceplatform.backend.account.AccountPrincipal
import com.freelanceplatform.backend.account.User
import com.freelanceplatform.backend.account.UserRepository
import com.freelanceplatform.backend.account.UserRole
import java.util.UUID
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Import
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.mock.web.MockHttpSession
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.context.HttpSessionSecurityContextRepository
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.transaction.annotation.Transactional
import kotlin.test.assertNotNull

@SpringBootTest
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration::class)
@Transactional
class TaskControllerSecurityIntegrationTest @Autowired constructor(
    private val mvc: MockMvc,
    private val users: UserRepository,
    private val tasks: TaskService,
    private val jdbc: JdbcTemplate,
) {
    @Test
    fun `only the authenticated owner can edit a draft`() {
        val owner = customer()
        val other = customer()
        val task = tasks.createDraft(assertNotNull(owner.id), "Draft", null)
        val url = "/api/tasks/${assertNotNull(task.id)}/edit"

        mvc.perform(get(url)).andExpect(status().isUnauthorized)
        mvc.perform(get(url).session(session(owner))).andExpect(status().isOk)
        mvc.perform(get(url).session(session(other))).andExpect(status().isNotFound)
    }

    @Test
    fun `a session with outdated credentials cannot access tasks`() {
        val user = customer()
        val session = session(user)
        jdbc.update("UPDATE users SET credential_version = credential_version + 1 WHERE id = ?", user.id)

        mvc.perform(get("/api/tasks/mine").session(session)).andExpect(status().isUnauthorized)
    }

    private fun customer(): User = users.saveAndFlush(
        User("test-${UUID.randomUUID()}@example.test", "test-hash", UserRole.CUSTOMER),
    )

    private fun session(user: User): MockHttpSession {
        val principal = AccountPrincipal(user, false)
        val authentication = UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.authorities)
        val context = SecurityContextHolder.createEmptyContext()
        context.authentication = authentication
        return MockHttpSession().apply {
            setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context)
        }
    }
}
