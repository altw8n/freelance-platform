package com.freelanceplatform.backend.profile

import com.freelanceplatform.backend.PostgresTestConfiguration
import com.freelanceplatform.backend.account.User
import com.freelanceplatform.backend.account.UserRepository
import com.freelanceplatform.backend.account.UserRole
import java.util.UUID
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.transaction.annotation.Transactional
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

@SpringBootTest
@Import(PostgresTestConfiguration::class)
@Transactional
class ProfileSkillsIntegrationTest @Autowired constructor(
    private val users: UserRepository,
    private val profiles: FreelancerProfileRepository,
    private val skills: ProfileSkillsRepository,
) {
    @Test
    fun `replacing skills persists their new order and removes old entries`() {
        val user = users.saveAndFlush(User("test-${UUID.randomUUID()}@example.test", "hash", UserRole.FREELANCER))
        val id = assertNotNull(user.id)
        profiles.saveAndFlush(FreelancerProfile(id, "Anna", "Smith", null, null, null, null))

        skills.replace(id, listOf("Kotlin", "Java"))
        assertEquals(listOf("Kotlin", "Java"), skills.list(id))
        skills.replace(id, listOf("SQL", "Kotlin"))
        assertEquals(listOf("SQL", "Kotlin"), skills.list(id))
        skills.replace(id, emptyList())
        assertEquals(emptyList(), skills.list(id))
    }
}
