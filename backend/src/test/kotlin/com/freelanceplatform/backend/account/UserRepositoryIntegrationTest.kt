package com.freelanceplatform.backend.account

import com.freelanceplatform.backend.PostgresTestConfiguration
import jakarta.persistence.EntityManager
import jakarta.persistence.PersistenceContext
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.transaction.annotation.Transactional
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

@SpringBootTest
@Import(PostgresTestConfiguration::class)
@Transactional
class UserRepositoryIntegrationTest @Autowired constructor(
    private val userRepository: UserRepository,
) {
    @PersistenceContext
    private lateinit var entityManager: EntityManager

    @Test
    fun `saves and reads customer from PostgreSQL`() {
        val email = "test-${UUID.randomUUID()}@example.test"
        val passwordHash = "test-hash"

        val saved = userRepository.saveAndFlush(
            User(email, passwordHash, UserRole.CUSTOMER),
        )
        val id = assertNotNull(saved.id)

        entityManager.clear()

        val loaded = userRepository.findById(id).orElseThrow()
        assertEquals(email, loaded.email)
        assertEquals(passwordHash, loaded.passwordHash)
        assertEquals(UserRole.CUSTOMER, loaded.role)
    }
}