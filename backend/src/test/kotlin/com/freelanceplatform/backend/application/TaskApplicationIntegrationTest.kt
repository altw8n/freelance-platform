package com.freelanceplatform.backend.application

import com.freelanceplatform.backend.account.User
import com.freelanceplatform.backend.account.UserRepository
import com.freelanceplatform.backend.account.UserRole
import com.freelanceplatform.backend.task.PricingType
import com.freelanceplatform.backend.task.TaskBudget
import com.freelanceplatform.backend.task.TaskBudgetType
import com.freelanceplatform.backend.task.TaskService
import com.freelanceplatform.backend.task.TaskStatus
import jakarta.persistence.EntityManager
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.http.HttpStatus
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException

@SpringBootTest
@Transactional
class TaskApplicationIntegrationTest @Autowired constructor(
    private val users: UserRepository,
    private val tasks: TaskService,
    private val applications: TaskApplicationService,
    private val database: JdbcTemplate,
    private val entityManager: EntityManager,
) {
    @Test
    fun `withdrawing keeps the offer in history but removes it from selection and feed counts`() {
        val owner = user(UserRole.CUSTOMER)
        val freelancer = freelancer()
        val candidate = freelancer()
        val task = tasks.createDraft(
            owner, "Бот для записи клиентов", "Нужен бот, который записывает клиентов и напоминает им о встрече.",
            TaskBudget(TaskBudgetType.OPEN_TO_OFFERS, pricingType = PricingType.HOURLY),
        )
        val taskId = checkNotNull(task.id)
        tasks.publishTask(taskId, owner)
        val proposal = CreateTaskApplicationRequest(
            price = 1200.toBigDecimal(),
            terms = "Реализую сценарий записи, форму и проверку ограничений с тестами.",
            pricingType = PricingType.HOURLY,
        )
        applications.create(taskId, freelancer, proposal)
        applications.create(taskId, candidate, proposal)
        val first = applications.listMine(freelancer, selectedOnly = false).single()
        val second = applications.listMine(candidate, selectedOnly = false).single()
        assertNull(first.durationDays)
        assertEquals(TaskApplicationState.SENT, first.state)
        assertEquals(HttpStatus.NOT_FOUND, assertFailsWith<ResponseStatusException> {
            applications.withdraw(taskId, second.id, freelancer)
        }.statusCode)

        applications.withdraw(taskId, first.id, freelancer)
        assertEquals(TaskApplicationState.WITHDRAWN, applications.listMine(freelancer, selectedOnly = false).single().state)
        assertEquals(1L, tasks.describeTasks(listOf(task)).single().applicationCount)
        assertFalse(tasks.canEdit(task))
        assertEquals(HttpStatus.CONFLICT, assertFailsWith<ResponseStatusException> {
            applications.create(taskId, freelancer, proposal)
        }.statusCode)
        assertEquals(HttpStatus.CONFLICT, assertFailsWith<ResponseStatusException> {
            applications.select(taskId, first.id, owner)
        }.statusCode)

        applications.select(taskId, second.id, owner)
        entityManager.flush()
        val order = applications.listMine(candidate, selectedOnly = true).single()
        assertEquals(TaskStatus.AGREEMENT, order.taskStatus)
        assertEquals(TaskApplicationState.SELECTED, order.state)
        assertFalse(order.canWithdraw)
        assertEquals(emptyList(), applications.listMine(freelancer, selectedOnly = true))
    }

    private fun user(role: UserRole): Long =
        checkNotNull(users.saveAndFlush(User("${UUID.randomUUID()}@example.test", "test-hash", role)).id)

    private fun freelancer(): Long {
        val id = user(UserRole.FREELANCER)
        database.update("INSERT INTO freelancer_profiles (user_id, first_name, last_name) VALUES (?, 'Анна', 'Петрова')", id)
        database.update("INSERT INTO freelancer_skills (user_id, position, skill) VALUES (?, 0, 'Kotlin')", id)
        database.update(
            """
            INSERT INTO portfolio_projects (owner_id, title, type, description, contribution, created_at, updated_at)
            VALUES (?, 'Проект', 'STUDY', 'Учебный проект', 'Разработка', now(), now())
            """.trimIndent(),
            id,
        )
        return id
    }
}
