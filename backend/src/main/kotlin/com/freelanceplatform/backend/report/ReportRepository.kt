package com.freelanceplatform.backend.report

import com.freelanceplatform.backend.account.UserRole
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EntityManager
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.LockModeType
import jakarta.persistence.Table
import jakarta.persistence.Tuple
import java.sql.Timestamp
import java.time.Instant
import java.time.OffsetDateTime
import org.hibernate.annotations.Generated
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Lock
import org.springframework.data.jpa.repository.Query
import org.springframework.stereotype.Repository

@Entity
@Table(name = "reports")
class ReportEntity(
    @field:Column(name = "reporter_id", nullable = false) val reporterId: Long,
    @field:Enumerated(EnumType.STRING) @field:Column(nullable = false) val category: ReportCategory,
    @field:Column(nullable = false) val description: String,
    @field:Column(name = "task_id") val taskId: Long? = null,
    @field:Column(name = "conversation_id") val conversationId: Long? = null,
    @field:Column(name = "message_id") val messageId: Long? = null,
    @field:Column(name = "review_id") val reviewId: Long? = null,
    @field:Column(name = "target_user_id") val targetUserId: Long? = null,
    @field:Column(name = "context_anchor_id") val anchorId: Long? = null,
) {
    @field:Id @field:GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null
        protected set
    @field:Enumerated(EnumType.STRING) @field:Column(nullable = false)
    var status: ReportStatus = ReportStatus.OPEN
    var response: String? = null
    @field:Column(name = "operator_notes") var notes: String? = null
    @field:Column(nullable = false) var revision: Int = 0
    @field:Generated @field:Column(name = "created_at", insertable = false, updatable = false)
    var createdAt: Instant? = null
        protected set
    @field:Generated @field:Column(name = "updated_at", insertable = false, updatable = false)
    var updatedAt: Instant? = null
        protected set

    fun response(): ReportResponse {
        val target = when {
            taskId != null -> ReportTargetType.TASK to taskId
            conversationId != null -> ReportTargetType.CONVERSATION to conversationId
            messageId != null -> ReportTargetType.MESSAGE to messageId
            reviewId != null -> ReportTargetType.REVIEW to reviewId
            targetUserId != null -> ReportTargetType.USER to targetUserId
            else -> error("Report has no target")
        }
        return ReportResponse(checkNotNull(id), target.first, checkNotNull(target.second), category, description, status, response, checkNotNull(createdAt), checkNotNull(updatedAt))
    }
}

@Entity
@Table(name = "moderation_actions")
class ModerationActionEntity(
    @field:Column(name = "report_id", nullable = false) val reportId: Long,
    @field:Column(name = "operator_id", nullable = false) val operatorId: Long,
    @field:Enumerated(EnumType.STRING) @field:Column(nullable = false) val kind: ModerationKind,
    val detail: String?,
) {
    @field:Id @field:GeneratedValue(strategy = GenerationType.IDENTITY) var id: Long? = null
        protected set
    @field:Generated @field:Column(name = "created_at", insertable = false, updatable = false) var createdAt: Instant? = null
        protected set
    fun response() = ModerationAction(checkNotNull(id), operatorId, kind, detail, checkNotNull(createdAt))
}

@Entity
@Table(name = "report_operators")
class ReportOperatorEntity(@field:Id @field:Column(name = "user_id") val userId: Long)

interface ReportJpaRepository : JpaRepository<ReportEntity, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ReportEntity r where r.id = :id")
    fun findLocked(id: Long): ReportEntity?
}
interface ModerationActionJpaRepository : JpaRepository<ModerationActionEntity, Long> {
    fun findAllByReportIdOrderByIdDesc(reportId: Long): List<ModerationActionEntity>
}
interface ReportOperatorJpaRepository : JpaRepository<ReportOperatorEntity, Long>

@Repository
class ReportRepository(
    private val reports: ReportJpaRepository,
    private val actions: ModerationActionJpaRepository,
    private val operators: ReportOperatorJpaRepository,
    private val em: EntityManager,
) {
    fun isOperator(userId: Long): Boolean = operators.existsById(userId)
    fun lockReporter(userId: Long) {
        scalar("SELECT id FROM users WHERE id = :id FOR NO KEY UPDATE", mapOf("id" to userId)) ?: error("User not found")
    }
    fun reachedLimit(userId: Long, limit: Int): Boolean = scalar(
        "SELECT EXISTS (SELECT 1 FROM reports WHERE reporter_id = :id AND created_at >= statement_timestamp() - interval '1 hour' OFFSET :offset LIMIT 1)",
        mapOf("id" to userId, "offset" to limit - 1),
    ) as Boolean

    fun insert(userId: Long, request: CreateReportRequest, anchor: Long?): ReportResponse {
        val entity = ReportEntity(
            reporterId = userId, category = request.category, description = request.description,
            taskId = request.targetId.takeIf { request.targetType == ReportTargetType.TASK },
            conversationId = request.targetId.takeIf { request.targetType == ReportTargetType.CONVERSATION },
            messageId = request.targetId.takeIf { request.targetType == ReportTargetType.MESSAGE },
            reviewId = request.targetId.takeIf { request.targetType == ReportTargetType.REVIEW },
            targetUserId = request.targetId.takeIf { request.targetType == ReportTargetType.USER }, anchorId = anchor,
        )
        return reports.saveAndFlush(entity).response()
    }

    fun list(userId: Long?, status: ReportStatus?, category: ReportCategory?, before: Long, limit: Int): ReportPage {
        val clauses = mutableListOf("r.id < :before")
        if (userId != null) clauses += "r.reporterId = :reporter"
        if (status != null) clauses += "r.status = :status"
        if (category != null) clauses += "r.category = :category"
        val query = em.createQuery("select r from ReportEntity r where ${clauses.joinToString(" and ")} order by r.id desc", ReportEntity::class.java)
            .setParameter("before", before).setMaxResults(limit + 1)
        if (userId != null) query.setParameter("reporter", userId)
        if (status != null) query.setParameter("status", status)
        if (category != null) query.setParameter("category", category)
        val rows = query.resultList.map { it.response() }
        val page = rows.take(limit)
        return ReportPage(page, if (rows.size > limit) page.last().id else null)
    }

    internal fun find(id: Long, locked: Boolean = false): StoredReport? {
        val report = if (locked) reports.findLocked(id) else reports.findById(id).orElse(null)
        return report?.let { StoredReport(it.response(), it.revision, it.notes, it.anchorId) }
    }
    fun update(id: Long, request: UpdateReportRequest) {
        val query = em.createNativeQuery("UPDATE reports SET status = :status, response = :response, operator_notes = :notes, updated_at = clock_timestamp(), revision = revision + 1 WHERE id = :id")
        query.setParameter("status", request.status.name).setParameter("response", request.response).setParameter("notes", request.operatorNotes).setParameter("id", id).executeUpdate()
        reports.findById(id).ifPresent { em.refresh(it) }
    }
    fun actions(reportId: Long): List<ModerationAction> = actions.findAllByReportIdOrderByIdDesc(reportId).map { it.response() }
    fun record(reportId: Long, actorId: Long, kind: ModerationKind, detail: String? = null) { actions.save(ModerationActionEntity(reportId, actorId, kind, detail)) }

    fun canReportTask(taskId: Long, viewerId: Long): Boolean = scalar("SELECT EXISTS (SELECT 1 FROM tasks WHERE id = :id AND (customer_id = :viewer OR publication_version > 0))", mapOf("id" to taskId, "viewer" to viewerId)) as Boolean
    fun reportedTask(taskId: Long): ReportedTask? = tuples("SELECT title, description FROM tasks WHERE id = :id", mapOf("id" to taskId)).singleOrNull()?.let { ReportedTask(it.get("title") as String?, it.get("description") as String?) }
    fun canReportUser(targetId: Long, viewerId: Long): Boolean = scalar(
        """SELECT :target <> :viewer AND (EXISTS (SELECT 1 FROM freelancer_profiles WHERE user_id = :target) OR EXISTS (
            SELECT 1 FROM conversations c JOIN task_applications a ON a.id = c.application_id JOIN tasks t ON t.id = a.task_id
            WHERE (t.customer_id = :viewer AND a.freelancer_id = :target) OR (t.customer_id = :target AND a.freelancer_id = :viewer)))""",
        mapOf("target" to targetId, "viewer" to viewerId),
    ) as Boolean
    fun canReportReview(reviewId: Long, viewerId: Long): Boolean = scalar("SELECT EXISTS (SELECT 1 FROM order_reviews WHERE id = :id AND (hidden_at IS NULL OR author_id = :viewer OR freelancer_id = :viewer))", mapOf("id" to reviewId, "viewer" to viewerId)) as Boolean
    fun messageConversation(messageId: Long): Long? = (scalar("SELECT conversation_id FROM messages WHERE id = :id", mapOf("id" to messageId)) as Number?)?.toLong()
    fun latestMessage(conversationId: Long): Long? = (scalar("SELECT id FROM messages WHERE conversation_id = :id ORDER BY created_at DESC, id DESC LIMIT 1", mapOf("id" to conversationId)) as Number?)?.toLong()

    fun context(conversationId: Long, anchorId: Long, reportedId: Long?): List<ReportContextMessage> {
        val slice = if (reportedId == null) {
            "SELECT * FROM messages WHERE conversation_id = :conversationId AND id <= :anchorId ORDER BY created_at DESC, id DESC LIMIT 5"
        } else {
            "(SELECT * FROM messages WHERE conversation_id = :conversationId AND id <= :reportedId ORDER BY created_at DESC, id DESC LIMIT 3) UNION ALL (SELECT * FROM messages WHERE conversation_id = :conversationId AND id > :reportedId AND id <= :anchorId ORDER BY created_at ASC, id ASC LIMIT 2)"
        }
        val params = mutableMapOf<String, Any>("conversationId" to conversationId, "anchorId" to anchorId)
        if (reportedId != null) params["reportedId"] = reportedId
        return tuples("SELECT s.*, t.customer_id FROM ($slice) s JOIN conversations c ON c.id = s.conversation_id JOIN task_applications a ON a.id = c.application_id JOIN tasks t ON t.id = a.task_id ORDER BY s.created_at, s.id", params).map {
            val id = it.number("id")
            ReportContextMessage(id, if (it.number("sender_id") == it.number("customer_id")) UserRole.CUSTOMER else UserRole.FREELANCER, it.get("body") as String, it.instant("created_at"), id == reportedId)
        }
    }
    private fun tuples(sql: String, params: Map<String, Any>): List<Tuple> {
        val query = em.createNativeQuery(sql, Tuple::class.java)
        params.forEach { (key, value) -> query.setParameter(key, value) }
        @Suppress("UNCHECKED_CAST") return query.resultList as List<Tuple>
    }
    private fun scalar(sql: String, params: Map<String, Any>): Any? {
        val query = em.createNativeQuery(sql)
        params.forEach { (key, value) -> query.setParameter(key, value) }
        return query.resultList.singleOrNull()
    }
    private fun Tuple.number(name: String): Long = (get(name) as Number).toLong()
    private fun Tuple.instant(name: String): Instant = when (val value = get(name)) {
        is Instant -> value
        is OffsetDateTime -> value.toInstant()
        is Timestamp -> value.toInstant()
        else -> error("Unexpected timestamp type: ${value?.javaClass}")
    }
}
