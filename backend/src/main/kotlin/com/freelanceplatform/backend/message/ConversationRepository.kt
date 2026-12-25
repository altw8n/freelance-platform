package com.freelanceplatform.backend.message

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EntityManager
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.persistence.Tuple
import java.sql.Timestamp
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository

@Entity
@Table(name = "conversations")
class ConversationEntity(
    @field:Column(name = "application_id", nullable = false) val applicationId: Long,
) {
    @field:Id
    @field:GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null
        protected set

    @field:Column(name = "last_activity_at", insertable = false, updatable = false)
    var lastActivityAt: Instant? = null
        protected set
}

@Entity
@Table(name = "messages")
class MessageEntity(
    @field:Column(name = "conversation_id", nullable = false) val conversationId: Long,
    @field:Column(name = "sender_id", nullable = false) val senderId: Long,
    @field:Column(name = "client_message_id", nullable = false) val clientMessageId: UUID,
    @field:Column(nullable = false) val body: String,
    @field:Column(name = "created_at", nullable = false) val createdAt: Instant,
) {
    @field:Id
    @field:GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null
        protected set
}

interface ConversationJpaRepository : JpaRepository<ConversationEntity, Long> {
    fun findByApplicationId(applicationId: Long): ConversationEntity?
    fun findAllByApplicationIdIn(applicationIds: Collection<Long>): List<ConversationEntity>

    @Modifying(flushAutomatically = true)
    @Query(value = "INSERT INTO conversations (application_id) VALUES (:applicationId) ON CONFLICT (application_id) DO NOTHING", nativeQuery = true)
    fun insertIfAbsent(applicationId: Long): Int
}

interface MessageJpaRepository : JpaRepository<MessageEntity, Long> {
    fun findByConversationIdAndId(conversationId: Long, id: Long): MessageEntity?
    fun findByConversationIdAndSenderIdAndClientMessageId(conversationId: Long, senderId: Long, key: UUID): MessageEntity?
}

@Repository
class ConversationRepository(
    private val conversations: ConversationJpaRepository,
    private val messages: MessageJpaRepository,
    private val entityManager: EntityManager,
) {
    fun findIds(applicationIds: Collection<Long>): Map<Long, Long> =
        if (applicationIds.isEmpty()) emptyMap() else conversations.findAllByApplicationIdIn(applicationIds)
            .associate { it.applicationId to checkNotNull(it.id) }

    fun findId(applicationId: Long): Long? = conversations.findByApplicationId(applicationId)?.id

    fun open(applicationId: Long): Long {
        conversations.insertIfAbsent(applicationId)
        return checkNotNull(findId(applicationId))
    }

    private val summaryQuery = """
        SELECT c.id AS id, t.id AS task_id, t.title AS title, c.last_activity_at AS last_activity_at,
            last_message.preview AS preview,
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

    fun list(userId: Long): List<ConversationResponse> = tupleQuery(
        """
        $summaryQuery
        WHERE c.application_id IN (
            SELECT a.id FROM tasks t JOIN task_applications a ON a.task_id = t.id WHERE t.customer_id = :userId
            UNION ALL SELECT id FROM task_applications WHERE freelancer_id = :userId
        )
        ORDER BY c.last_activity_at DESC, c.id DESC
        """.trimIndent(), mapOf("userId" to userId),
    ).map { it.summary() }

    fun findForParticipant(id: Long, userId: Long): ConversationResponse? = tupleQuery(
        "$summaryQuery WHERE c.id = :id AND (t.customer_id = :userId OR a.freelancer_id = :userId)",
        mapOf("id" to id, "userId" to userId),
    ).singleOrNull()?.summary()

    fun findForTask(taskId: Long, userId: Long): Long? = scalar(
        """
        SELECT c.id FROM tasks t JOIN task_applications a ON a.task_id = t.id
        JOIN conversations c ON c.application_id = a.id
        WHERE t.id = :taskId AND (a.freelancer_id = :userId OR (t.customer_id = :userId AND a.id = t.selected_application_id))
        """.trimIndent(), mapOf("taskId" to taskId, "userId" to userId),
    )?.let { (it as Number).toLong() }

    fun isParticipant(id: Long, userId: Long): Boolean = scalar(
        """
        SELECT EXISTS (SELECT 1 FROM conversations c JOIN task_applications a ON a.id = c.application_id
          JOIN tasks t ON t.id = a.task_id WHERE c.id = :id AND (t.customer_id = :userId OR a.freelancer_id = :userId))
        """.trimIndent(), mapOf("id" to id, "userId" to userId),
    ) as Boolean

    fun cursorTime(id: Long, messageId: Long): OffsetDateTime? =
        messages.findByConversationIdAndId(id, messageId)?.createdAt?.atOffset(ZoneOffset.UTC)

    fun history(id: Long, userId: Long, cursorId: Long?, cursorTime: OffsetDateTime?, newestFirst: Boolean, limit: Int): List<MessageResponse> {
        val operator = if (newestFirst) "<" else ">"
        val direction = if (newestFirst) "DESC" else "ASC"
        val boundary = if (cursorId == null) "" else "AND (created_at, id) $operator (:cursorTime, :cursorId)"
        val params = mutableMapOf<String, Any>("id" to id, "limit" to limit)
        if (cursorId != null) {
            params["cursorTime"] = checkNotNull(cursorTime)
            params["cursorId"] = cursorId
        }
        return tupleQuery("SELECT id, sender_id, body, created_at FROM messages WHERE conversation_id = :id $boundary ORDER BY created_at $direction, id $direction LIMIT :limit", params)
            .map { it.message(userId) }
    }

    fun lockSender(userId: Long) {
        scalar("SELECT id FROM users WHERE id = :userId FOR NO KEY UPDATE", mapOf("userId" to userId)) ?: error("User not found")
    }

    fun findSent(id: Long, userId: Long, key: UUID): MessageResponse? =
        messages.findByConversationIdAndSenderIdAndClientMessageId(id, userId, key)?.let {
            MessageResponse(checkNotNull(it.id), it.senderId == userId, it.body, it.createdAt)
        }

    fun reachedLimit(userId: Long, windowSeconds: Int, limit: Int): Boolean = scalar(
        """
        SELECT EXISTS (SELECT 1 FROM messages WHERE sender_id = :userId
            AND created_at >= statement_timestamp() - make_interval(secs => :windowSeconds) OFFSET :offset LIMIT 1)
        """.trimIndent(), mapOf("userId" to userId, "windowSeconds" to windowSeconds, "offset" to limit - 1),
    ) as Boolean

    fun send(id: Long, userId: Long, key: UUID, body: String): MessageResponse = tupleQuery(
        """
        WITH activity AS (UPDATE conversations SET last_activity_at = greatest(last_activity_at, clock_timestamp())
            WHERE id = :id RETURNING last_activity_at)
        INSERT INTO messages (conversation_id, sender_id, client_message_id, body, created_at)
        SELECT :id, :userId, :key, :body, last_activity_at FROM activity
        RETURNING id, sender_id, body, created_at
        """.trimIndent(), mapOf("id" to id, "userId" to userId, "key" to key, "body" to body),
    ).single().message(userId)

    private fun tupleQuery(sql: String, params: Map<String, Any>): List<Tuple> {
        val query = entityManager.createNativeQuery(sql, Tuple::class.java)
        params.forEach { (name, value) -> query.setParameter(name, value) }
        @Suppress("UNCHECKED_CAST")
        return query.resultList as List<Tuple>
    }

    private fun scalar(sql: String, params: Map<String, Any>): Any? {
        val query = entityManager.createNativeQuery(sql)
        params.forEach { (name, value) -> query.setParameter(name, value) }
        return query.resultList.singleOrNull()
    }

    private fun Tuple.summary() = ConversationResponse(
        number("id"), number("task_id"), get("title") as String?, get("other_name") as String,
        number("other_user_id"), instant("last_activity_at"), get("preview") as String?,
    )

    private fun Tuple.message(userId: Long) = MessageResponse(number("id"), number("sender_id") == userId, get("body") as String, instant("created_at"))
    private fun Tuple.number(name: String): Long = (get(name) as Number).toLong()
    private fun Tuple.instant(name: String): Instant = when (val value = get(name)) {
        is Instant -> value
        is OffsetDateTime -> value.toInstant()
        is Timestamp -> value.toInstant()
        else -> error("Unexpected timestamp type: ${value?.javaClass}")
    }
}
