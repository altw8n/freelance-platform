package com.freelanceplatform.backend.message

import com.freelanceplatform.backend.PostgresTestConfiguration
import com.freelanceplatform.backend.account.User
import com.freelanceplatform.backend.account.UserRepository
import com.freelanceplatform.backend.account.UserRole
import com.freelanceplatform.backend.task.TaskBudget
import com.freelanceplatform.backend.task.TaskBudgetType
import com.freelanceplatform.backend.task.TaskService
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.http.HttpStatus
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException

@SpringBootTest
@Import(PostgresTestConfiguration::class)
@Transactional
class ConversationIntegrationTest @Autowired constructor(
    private val users: UserRepository,
    private val tasks: TaskService,
    private val conversations: ConversationService,
    private val database: JdbcTemplate,
) {
    @Test
    fun `dialogs remain private and the original participants can write after cancellation or withdrawal`() {
        val owner = user(UserRole.CUSTOMER)
        val candidate = user(UserRole.FREELANCER)
        val outsider = user(UserRole.CUSTOMER)
        val taskId = checkNotNull(tasks.createDraft(
            owner,
            "Бот для бронирования",
            "Нужен бот для бронирования, который покажет клиенту доступные даты.",
            TaskBudget(TaskBudgetType.OPEN_TO_OFFERS),
        ).id)
        tasks.publishTask(taskId, owner)
        database.update(
            "INSERT INTO freelancer_profiles (user_id, first_name, last_name) VALUES (?, 'Анна', 'Петрова')",
            candidate,
        )
        val offer = checkNotNull(database.queryForObject(
            """
            INSERT INTO task_applications (task_id, freelancer_id, price, terms, created_at)
            VALUES (?, ?, 1200, 'Старый отклик', NULL) RETURNING id
            """.trimIndent(),
            Long::class.javaObjectType, taskId, candidate,
        ))
        val chatId = conversations.open(taskId, offer, owner).id
        assertEquals(chatId, conversations.open(taskId, offer, owner).id)
        val question = SendMessageRequest(UUID.randomUUID(), "Когда можно посмотреть материалы?")
        val first = conversations.send(chatId, candidate, question)
        assertEquals(first, conversations.send(chatId, candidate, question))
        assertEquals(HttpStatus.CONFLICT, assertFailsWith<ResponseStatusException> {
            conversations.send(chatId, candidate, question.copy(body = "Новый текст"))
        }.statusCode)
        assertEquals(HttpStatus.NOT_FOUND, assertFailsWith<ResponseStatusException> {
            conversations.history(chatId, outsider, null, null, 30)
        }.statusCode)
        assertEquals(emptyList(), conversations.list(outsider))

        database.update("UPDATE task_applications SET closure_reason = 'WITHDRAWN' WHERE id = ?", offer)
        database.update("UPDATE tasks SET status = 'CANCELLED' WHERE id = ?", taskId)
        val second = conversations.send(chatId, owner, SendMessageRequest(UUID.randomUUID(), "Материалы уже готовы."))
        val latest = conversations.history(chatId, candidate, null, null, 1)
        assertEquals(listOf(second.id), latest.messages.map { it.id })
        assertTrue(latest.hasMore)
        val older = conversations.history(chatId, candidate, latest.messages.single().id, null, 1)
        assertEquals(listOf(first.id), older.messages.map { it.id })
        val updates = conversations.history(chatId, owner, null, first.id, 30)
        assertEquals(listOf(second), updates.messages)
        assertEquals("Материалы уже готовы.", conversations.list(candidate).single().lastMessage)
    }

    private fun user(role: UserRole): Long =
        checkNotNull(users.saveAndFlush(User("${UUID.randomUUID()}@example.test", "test-hash", role)).id)
}
