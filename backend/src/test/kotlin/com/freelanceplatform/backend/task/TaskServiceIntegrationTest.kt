package com.freelanceplatform.backend.task

import com.freelanceplatform.backend.PostgresTestConfiguration
import com.freelanceplatform.backend.account.User
import com.freelanceplatform.backend.account.UserRepository
import com.freelanceplatform.backend.account.UserRole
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
import kotlin.test.assertNull

@SpringBootTest
@Import(PostgresTestConfiguration::class)
@Transactional
class TaskServiceIntegrationTest @Autowired constructor(
    private val userRepository: UserRepository,
    private val taskService: TaskService,
    private val taskRepository: TaskRepository,
) {
    @PersistenceContext
    private lateinit var entityManager: EntityManager

    @Test
    fun `saves a draft with only a title`() {
        val customer = userRepository.saveAndFlush(
            User("test-${UUID.randomUUID()}@example.test", "test-hash", UserRole.CUSTOMER),
        )
        val customerId = assertNotNull(customer.id)
        val draft = taskService.createDraft(
            customerId = customerId,
            title = "task title",
            description = null,
        )
        val draftId = assertNotNull(draft.id)
        entityManager.flush()
        entityManager.clear()
        val saved = taskRepository.findById(draftId).orElseThrow()
        assertEquals(customerId, saved.customerId)
        assertEquals(TaskStatus.DRAFT, saved.status)
        assertEquals("task title", saved.title)
        assertNull(saved.description)
    }
}
