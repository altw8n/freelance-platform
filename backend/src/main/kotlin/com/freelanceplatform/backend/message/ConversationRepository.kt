package com.freelanceplatform.backend.message

import java.sql.ResultSet
import java.time.OffsetDateTime
import java.util.UUID
import kotlin.jvm.optionals.getOrNull
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

@Repository
class ConversationRepository(private val jdbc: JdbcClient) {
    fun findId(applicationId: Long): Long? =
        jdbc.sql("SELECT id FROM conversations WHERE application_id = :applicationId")
            .param("applicationId", applicationId).query(Long::class.javaObjectType).optional().getOrNull()

    fun open(applicationId: Long): Long {
        jdbc.sql(
            "INSERT INTO conversations (application_id) VALUES (:applicationId) ON CONFLICT (application_id) DO NOTHING",
        ).param("applicationId", applicationId).update()
        return checkNotNull(findId(applicationId))
    }

    private val summaryQuery = """
        SELECT c.id, t.id AS task_id, t.title, c.last_activity_at, last_message.preview,
            CASE WHEN t.customer_id = :userId THEN concat_ws(' ', p.first_name, p.last_name)
                 ELSE 'Заказчик' END AS other_name,
            CASE WHEN t.customer_id = :userId THEN a.freelancer_id ELSE t.customer_id END AS other_user_id
        FROM conversations c
        JOIN task_applications a ON a.id = c.application_id
        JOIN tasks t ON t.id = a.task_id
        JOIN freelancer_profiles p ON p.user_id = a.freelancer_id
        LEFT JOIN LATERAL (
            SELECT left(m.body, 160) AS preview
            FROM messages m WHERE m.conversation_id = c.id
            ORDER BY m.created_at DESC, m.id DESC LIMIT 1
        ) last_message ON true
    """.trimIndent()

    fun list(userId: Long): List<ConversationResponse> =
        jdbc.sql(
            """
            $summaryQuery
            WHERE c.application_id IN (
                SELECT a.id
                FROM tasks t JOIN task_applications a ON a.task_id = t.id
                WHERE t.customer_id = :userId
                UNION ALL
                SELECT id FROM task_applications WHERE freelancer_id = :userId
            )
            ORDER BY c.last_activity_at DESC, c.id DESC
            """.trimIndent(),
        ).param("userId", userId).query { row, _ -> row.summary() }.list()

    fun findForParticipant(id: Long, userId: Long): ConversationResponse? =
        jdbc.sql("$summaryQuery WHERE c.id = :id AND (t.customer_id = :userId OR a.freelancer_id = :userId)")
            .param("id", id).param("userId", userId)
            .query { row, _ -> row.summary() }.optional().getOrNull()

    fun findForTask(taskId: Long, userId: Long): Long? =
        jdbc.sql(
            """
            SELECT c.id FROM tasks t
            JOIN task_applications a ON a.task_id = t.id
            JOIN conversations c ON c.application_id = a.id
            WHERE t.id = :taskId AND (
                a.freelancer_id = :userId OR (t.customer_id = :userId AND a.id = t.selected_application_id)
            )
            """.trimIndent(),
        ).param("taskId", taskId).param("userId", userId)
            .query(Long::class.javaObjectType).optional().getOrNull()

    fun isParticipant(id: Long, userId: Long): Boolean =
        jdbc.sql(
            """
            SELECT EXISTS (
                SELECT 1 FROM conversations c
                JOIN task_applications a ON a.id = c.application_id
                JOIN tasks t ON t.id = a.task_id
                WHERE c.id = :id AND (t.customer_id = :userId OR a.freelancer_id = :userId)
            )
            """.trimIndent(),
        ).param("id", id).param("userId", userId).query(Boolean::class.javaObjectType).single()

    fun cursorTime(id: Long, messageId: Long): OffsetDateTime? =
        jdbc.sql("SELECT created_at FROM messages WHERE conversation_id = :id AND id = :messageId")
            .param("id", id).param("messageId", messageId)
            .query(OffsetDateTime::class.java).optional().getOrNull()

    fun history(
        id: Long, userId: Long, cursorId: Long?, cursorTime: OffsetDateTime?, newestFirst: Boolean, limit: Int,
    ): List<MessageResponse> {
        val operator = if (newestFirst) "<" else ">"
        val direction = if (newestFirst) "DESC" else "ASC"
        val boundary = if (cursorId == null) "" else "AND (created_at, id) $operator (:cursorTime, :cursorId)"
        val query = jdbc.sql(
            """
            SELECT id, sender_id, body, created_at
            FROM messages WHERE conversation_id = :id $boundary
            ORDER BY created_at $direction, id $direction LIMIT :limit
            """.trimIndent(),
        ).param("id", id).param("limit", limit)
        if (cursorId != null) {
            query.param("cursorTime", checkNotNull(cursorTime)).param("cursorId", cursorId)
        }
        return query.query { row, _ -> row.message(userId) }.list()
    }

    fun lockSender(userId: Long) {
        jdbc.sql("SELECT id FROM users WHERE id = :userId FOR NO KEY UPDATE")
            .param("userId", userId).query(Long::class.javaObjectType).single()
    }

    fun findSent(id: Long, userId: Long, key: UUID): MessageResponse? =
        jdbc.sql(
            "SELECT id, sender_id, body, created_at FROM messages " +
                "WHERE conversation_id = :id AND sender_id = :userId AND client_message_id = :key",
        ).param("id", id).param("userId", userId).param("key", key)
            .query { row, _ -> row.message(userId) }.optional().getOrNull()

    fun reachedLimit(userId: Long, windowSeconds: Int, limit: Int): Boolean =
        jdbc.sql(
            """
            SELECT EXISTS (
                SELECT 1 FROM messages
                WHERE sender_id = :userId AND created_at >= statement_timestamp() - make_interval(secs => :windowSeconds)
                OFFSET :offset LIMIT 1
            )
            """.trimIndent(),
        ).param("userId", userId).param("windowSeconds", windowSeconds).param("offset", limit - 1)
            .query(Boolean::class.javaObjectType).single()

    fun send(id: Long, userId: Long, key: UUID, body: String): MessageResponse =
        jdbc.sql(
            """
            WITH activity AS (
                UPDATE conversations SET last_activity_at = greatest(last_activity_at, clock_timestamp())
                WHERE id = :id
                RETURNING last_activity_at
            )
            INSERT INTO messages (conversation_id, sender_id, client_message_id, body, created_at)
            SELECT :id, :userId, :key, :body, last_activity_at FROM activity
            RETURNING id, sender_id, body, created_at
            """.trimIndent(),
        ).param("id", id).param("userId", userId).param("key", key).param("body", body)
            .query { row, _ -> row.message(userId) }.single()

    private fun ResultSet.summary() = ConversationResponse(
        getLong("id"), getLong("task_id"), getString("title"), getString("other_name"), getLong("other_user_id"),
        getObject("last_activity_at", OffsetDateTime::class.java).toInstant(), getString("preview"),
    )

    private fun ResultSet.message(userId: Long) = MessageResponse(
        getLong("id"), getLong("sender_id") == userId, getString("body"),
        getObject("created_at", OffsetDateTime::class.java).toInstant(),
    )
}
