package com.freelanceplatform.backend.task

import com.freelanceplatform.backend.account.User
import com.freelanceplatform.backend.account.UserRepository
import com.freelanceplatform.backend.account.UserRole
import jakarta.persistence.EntityManager
import jakarta.persistence.PersistenceContext
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.transaction.annotation.Transactional
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull

@SpringBootTest
@Transactional
class TaskPublicationIntegrationTest @Autowired constructor(
    private val userRepository: UserRepository,
    private val taskService: TaskService,
    private val taskRepository: TaskRepository,
) {
    @PersistenceContext
    private lateinit var entityManager: EntityManager

    @Test
    fun `draft appears in feed after publication`() {
        val customerId = createCustomer()
        val taskId = createDraft(customerId)
        assertFalse(taskService.listPublishedTasks().any { it.id == taskId })
        taskService.publishTask(taskId, customerId)
        entityManager.flush()
        entityManager.clear()
        val published = taskService.listPublishedTasks().single { it.id == taskId }
        assertEquals(TaskStatus.PUBLISHED, published.status)
        assertEquals(customerId, published.customerId)
        assertEquals(TaskBudgetType.FIXED, published.budgetType)
        assertEquals(30_000, published.budgetAmount)
    }

    @Test
    fun `draft without a budget cannot be published`() {
        val customerId = createCustomer()
        val draft = taskService.createDraft(customerId, "Бот для записи", "Подтверждать заявки")
        val taskId = assertNotNull(draft.id)

        assertFailsWith<TaskPublicationException> { taskService.publishTask(taskId, customerId) }
        assertEquals(TaskStatus.DRAFT, draft.status)
    }

    @Test
    fun `switching to open offers removes the amount and allows publication`() {
        val customerId = createCustomer()
        val taskId = createDraft(customerId)

        taskService.updateDraft(taskId, customerId, null, null, TaskBudget(TaskBudgetType.OPEN_TO_OFFERS))
        taskService.publishTask(taskId, customerId)
        entityManager.flush()
        entityManager.clear()

        val published = taskRepository.findById(taskId).orElseThrow()
        assertEquals(TaskStatus.PUBLISHED, published.status)
        assertEquals(TaskBudgetType.OPEN_TO_OFFERS, published.budgetType)
        assertEquals(null, published.budgetAmount)
    }

    @Test
    fun `another customer cannot publish the draft`() {
        val taskId = createDraft(createCustomer())
        val otherCustomerId = createCustomer()

        assertFailsWith<IllegalArgumentException> {
            taskService.publishTask(taskId, otherCustomerId)
        }
        assertEquals(TaskStatus.DRAFT, taskRepository.findById(taskId).orElseThrow().status)
    }

    @Test
    fun `my tasks includes drafts and publications only for the current customer`() {
        val customerId = createCustomer()
        val publishedId = createDraft(customerId)
        taskService.publishTask(publishedId, customerId)
        val draftId = createDraft(customerId)

        val otherCustomerId = createCustomer()
        createDraft(otherCustomerId)
        taskService.publishTask(createDraft(otherCustomerId), otherCustomerId)

        entityManager.flush()
        entityManager.clear()

        val myTasks = taskService.listCustomerTasks(customerId)
        assertEquals(listOf(draftId, publishedId), myTasks.map { it.id })
        assertEquals(listOf(TaskStatus.DRAFT, TaskStatus.PUBLISHED), myTasks.map { it.status })
    }

    @Test
    fun `an already published task cannot be published again`() {
        val customerId = createCustomer()
        val taskId = createDraft(customerId)
        taskService.publishTask(taskId, customerId)

        assertFailsWith<IllegalStateException> {
            taskService.publishTask(taskId, customerId)
        }
    }

    private fun createCustomer(): Long {
        val user = User("test-${UUID.randomUUID()}@example.test", "test-hash", UserRole.CUSTOMER)
        return assertNotNull(userRepository.saveAndFlush(user).id)
    }

    private fun createDraft(customerId: Long): Long {
        val task = taskService.createDraft(
            customerId, "Бот для записи", "Подтверждать заявки", TaskBudget(TaskBudgetType.FIXED, 30_000),
        )
        return assertNotNull(task.id)
    }
}
