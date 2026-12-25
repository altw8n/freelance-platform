package com.freelanceplatform.backend.account

import com.freelanceplatform.backend.PostgresTestConfiguration
import java.util.UUID
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

@SpringBootTest
@Import(PostgresTestConfiguration::class)
@Transactional
class AccountEmailIntegrationTest @Autowired constructor(
    private val users: UserRepository,
    private val mail: AccountEmailService,
    private val passwords: PasswordEncoder,
) {
    @Test
    fun `password reset consumes its token and invalidates earlier credentials`() {
        val email = "test-${UUID.randomUUID()}@example.test"
        val user = users.saveAndFlush(User(email, checkNotNull(passwords.encode("old-password")), UserRole.CUSTOMER))
        val id = assertNotNull(user.id)
        val token = assertNotNull(mail.issue(email, AccountEmailPurpose.RESET_PASSWORD))
        mail.resetPassword(token, "new-password")
        users.flush()

        val updated = users.findById(id).orElseThrow()
        assertTrue(passwords.matches("new-password", updated.passwordHash))
        assertEquals(1L, updated.credentialVersion)
        assertFailsWith<ResponseStatusException> { mail.resetPassword(token, "another-password") }
    }
}
