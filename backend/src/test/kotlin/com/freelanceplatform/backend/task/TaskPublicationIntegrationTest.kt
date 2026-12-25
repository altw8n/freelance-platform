package com.freelanceplatform.backend.task

import com.freelanceplatform.backend.PostgresTestConfiguration
import com.freelanceplatform.backend.account.User
import com.freelanceplatform.backend.account.UserRepository
import com.freelanceplatform.backend.account.UserRole
import com.freelanceplatform.backend.application.TaskApplicationState
import jakarta.persistence.EntityManager
import jakarta.persistence.PersistenceContext
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.transaction.annotation.Transactional
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@SpringBootTest
@Import(PostgresTestConfiguration::class)
@Transactional
class TaskPublicationIntegrationTest @Autowired constructor(
    private val userRepository: UserRepository,
    private val taskService: TaskService,
    private val taskRepository: TaskRepository,
) {
    @PersistenceContext
    private lateinit var entityManager: EntityManager

    @Test
    fun `task details reflect the viewer and hide drafts`() {
        val customerId = createCustomer()
        val otherCustomerId = createCustomer()
        val freelancerId = assertNotNull(userRepository.saveAndFlush(
            User("test-${UUID.randomUUID()}@example.test", "test-hash", UserRole.FREELANCER),
        ).id)
        val taskId = createDraft(customerId)

        assertFailsWith<TaskNotFoundException> { taskService.getTaskDetails(taskId, customerId) }
        taskService.publishTask(taskId, customerId)
        entityManager.flush()
        entityManager.clear()

        val owner = taskService.getTaskDetails(taskId, customerId)
        assertEquals(taskId, owner.task.id)
        assertEquals(0L, owner.task.applicationCount)
        assertTrue(owner.isOwner)
        assertTrue(owner.canEdit)
        assertNull(owner.applicationState)
        assertNull(owner.conversationId)
        assertFalse(owner.hasAgreement)

        val customer = taskService.getTaskDetails(taskId, otherCustomerId)
        assertFalse(customer.isOwner)
        assertFalse(customer.canEdit)
        assertNull(customer.applicationState)

        val freelancer = taskService.getTaskDetails(taskId, freelancerId)
        assertFalse(freelancer.isOwner)
        assertFalse(freelancer.canEdit)
        assertEquals(TaskApplicationState.PROFILE_REQUIRED, freelancer.applicationState)
        assertNull(freelancer.conversationId)
        assertFalse(freelancer.hasAgreement)
    }

    @Test
    fun `draft appears in feed after publication`() {
        val customerId = createCustomer()
        val taskId = createDraft(customerId)
        assertFalse(taskService.listFeed("Бот для записи", null, null, null, null, 50).items.any { it.id == taskId })
        taskService.publishTask(taskId, customerId)
        entityManager.flush()
        entityManager.clear()
        val published = taskService.listFeed("БОТ ДЛЯ ЗАПИСИ", null, PricingType.FIXED, BudgetFilter.KNOWN, null, 50)
            .items.single { it.id == taskId }
        assertEquals(TaskStatus.OPEN, published.status)
        assertEquals(TaskBudgetType.FIXED, published.budget.type)
        assertEquals(30_000, published.budget.amount)
        assertNotNull(published.publishedAt)
    }

    @Test
    fun `hourly budget filters and cursor preserve distinct pages`() {
        val customerId = createCustomer()
        val title = "Проект ${UUID.randomUUID()}"
        val description = "Нужно сделать бота, который подтверждает заявки клиентов."
        val fixedId = assertNotNull(taskService.createDraft(customerId, title, description,
            TaskBudget(TaskBudgetType.FIXED, 30_000)).id)
        val rangeId = assertNotNull(taskService.createDraft(customerId, title, description,
            TaskBudget(TaskBudgetType.HOURLY_RANGE, pricingType = PricingType.HOURLY, hourlyMin = 700, hourlyMax = 1200)).id)
        val unknownId = assertNotNull(taskService.createDraft(customerId, title, description,
            TaskBudget(TaskBudgetType.OPEN_TO_OFFERS, pricingType = PricingType.HOURLY)).id)
        listOf(fixedId, rangeId, unknownId).forEach { taskService.publishTask(it, customerId) }
        entityManager.flush()
        entityManager.clear()

        val firstPage = taskService.listFeed(title, null, PricingType.HOURLY, null, null, 1)
        val secondPage = taskService.listFeed(title, null, PricingType.HOURLY, null, assertNotNull(firstPage.nextCursor), 1)
        assertEquals(listOf(unknownId, rangeId), (firstPage.items + secondPage.items).map { it.id })
        assertEquals(null, secondPage.nextCursor)
        val known = taskService.listFeed(title, null, PricingType.HOURLY, BudgetFilter.KNOWN, null, 10)
        assertEquals(listOf(rangeId), known.items.map { it.id })
    }

    @Test
    fun `draft without a budget cannot be published`() {
        val customerId = createCustomer()
        val draft = taskService.createDraft(customerId, "Бот для записи", "Нужно сделать бота, который подтверждает заявки клиентов.")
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
        assertEquals(TaskStatus.OPEN, published.status)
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
        assertEquals(listOf(TaskStatus.DRAFT, TaskStatus.OPEN), myTasks.map { it.status })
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
            customerId, "Бот для записи", "Нужно сделать бота, который подтверждает заявки клиентов.", TaskBudget(TaskBudgetType.FIXED, 30_000),
        )
        return assertNotNull(task.id)
    }
}
