package com.freelanceplatform.backend.report

import com.freelanceplatform.backend.account.UserRole
import java.sql.ResultSet
import java.sql.Types
import java.time.OffsetDateTime
import kotlin.jvm.optionals.getOrNull
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

@Repository
class ReportRepository(private val jdbc: JdbcClient) {
    fun isOperator(userId: Long): Boolean =
        jdbc.sql("SELECT EXISTS (SELECT 1 FROM report_operators WHERE user_id = :id)")
            .param("id", userId).query(Boolean::class.javaObjectType).single()

    fun lockReporter(userId: Long) {
        jdbc.sql("SELECT id FROM users WHERE id = :id FOR NO KEY UPDATE")
            .param("id", userId).query(Long::class.javaObjectType).single()
    }

    fun reachedLimit(userId: Long, limit: Int): Boolean =
        jdbc.sql(
            """
            SELECT EXISTS (
                SELECT 1 FROM reports WHERE reporter_id = :id AND created_at >= statement_timestamp() - interval '1 hour'
                OFFSET :offset LIMIT 1
            )
            """.trimIndent(),
        ).param("id", userId).param("offset", limit - 1).query(Boolean::class.javaObjectType).single()

    fun insert(userId: Long, request: CreateReportRequest, anchor: Long?): ReportResponse =
        jdbc.sql(
            """
            INSERT INTO reports (reporter_id, ${request.targetType.column}, category, description, context_anchor_id)
            VALUES (:reporter, :targetId, :category, :description, :anchor) RETURNING *
            """.trimIndent(),
        ).param("reporter", userId).param("targetId", request.targetId).param("category", request.category.name)
            .param("description", request.description).param("anchor", anchor, Types.BIGINT)
            .query { row, _ -> row.report() }.single()

    fun list(userId: Long?, status: ReportStatus?, category: ReportCategory?, before: Long, limit: Int): ReportPage {
        val clauses = mutableListOf("id < :before")
        if (userId != null) clauses += "reporter_id = :reporter"
        if (status != null) clauses += "status = :status"
        if (category != null) clauses += "category = :category"
        val query = jdbc.sql("SELECT * FROM reports WHERE ${clauses.joinToString(" AND ")} ORDER BY id DESC LIMIT :limit")
            .param("before", before).param("limit", limit + 1)
        if (userId != null) query.param("reporter", userId)
        if (status != null) query.param("status", status.name)
        if (category != null) query.param("category", category.name)
        val rows = query.query { row, _ -> row.report() }.list()
        val page = rows.take(limit)
        return ReportPage(page, if (rows.size > limit) page.last().id else null)
    }

    internal fun find(id: Long, locked: Boolean = false): StoredReport? {
        val lock = if (locked) " FOR UPDATE" else ""
        return jdbc.sql("SELECT * FROM reports WHERE id = :id$lock").param("id", id)
            .query { row, _ ->
                StoredReport(row.report(), row.getInt("revision"), row.getString("operator_notes"), row.longOrNull("context_anchor_id"))
            }.optional().getOrNull()
    }

    fun update(id: Long, request: UpdateReportRequest) {
        jdbc.sql(
            """
            UPDATE reports SET status = :status, response = :response, operator_notes = :notes,
                updated_at = clock_timestamp(), revision = revision + 1
            WHERE id = :id
            """.trimIndent(),
        ).param("status", request.status.name).param("response", request.response, Types.VARCHAR)
            .param("notes", request.operatorNotes, Types.VARCHAR).param("id", id).update()
    }

    fun actions(reportId: Long): List<ModerationAction> =
        jdbc.sql("SELECT * FROM moderation_actions WHERE report_id = :id ORDER BY id DESC").param("id", reportId)
            .query { row, _ ->
                ModerationAction(
                    row.getLong("id"), row.getLong("operator_id"), ModerationKind.valueOf(row.getString("kind")),
                    row.getString("detail"), row.instant("created_at"),
                )
            }.list()

    fun record(reportId: Long, actorId: Long, kind: ModerationKind, detail: String? = null) {
        jdbc.sql(
            "INSERT INTO moderation_actions (report_id, operator_id, kind, detail) VALUES (:id, :actorId, :kind, :detail)",
        ).param("id", reportId).param("actorId", actorId).param("kind", kind.name)
            .param("detail", detail, Types.VARCHAR).update()
    }

    fun canReportTask(taskId: Long, viewerId: Long): Boolean =
        jdbc.sql("SELECT EXISTS (SELECT 1 FROM tasks WHERE id = :id AND (customer_id = :viewer OR publication_version > 0))")
            .param("id", taskId).param("viewer", viewerId).query(Boolean::class.javaObjectType).single()

    fun reportedTask(taskId: Long): ReportedTask? =
        jdbc.sql("SELECT title, description FROM tasks WHERE id = :id").param("id", taskId)
            .query { row, _ -> ReportedTask(row.getString("title"), row.getString("description")) }
            .optional().getOrNull()

    fun canReportUser(targetId: Long, viewerId: Long): Boolean =
        jdbc.sql(
            """
            SELECT :target <> :viewer AND (
                EXISTS (SELECT 1 FROM freelancer_profiles WHERE user_id = :target)
                OR EXISTS (
                    SELECT 1 FROM conversations c
                    JOIN task_applications a ON a.id = c.application_id
                    JOIN tasks t ON t.id = a.task_id
                    WHERE (t.customer_id = :viewer AND a.freelancer_id = :target)
                        OR (t.customer_id = :target AND a.freelancer_id = :viewer)
                )
            )
            """.trimIndent(),
        ).param("target", targetId).param("viewer", viewerId).query(Boolean::class.javaObjectType).single()

    fun canReportReview(reviewId: Long, viewerId: Long): Boolean =
        jdbc.sql(
            """
            SELECT EXISTS (SELECT 1 FROM order_reviews WHERE id = :id
                AND (hidden_at IS NULL OR author_id = :viewer OR freelancer_id = :viewer))
            """.trimIndent(),
        ).param("id", reviewId).param("viewer", viewerId).query(Boolean::class.javaObjectType).single()

    fun messageConversation(messageId: Long): Long? =
        jdbc.sql("SELECT conversation_id FROM messages WHERE id = :id")
            .param("id", messageId).query(Long::class.javaObjectType).optional().getOrNull()

    fun latestMessage(conversationId: Long): Long? =
        jdbc.sql("SELECT id FROM messages WHERE conversation_id = :id ORDER BY created_at DESC, id DESC LIMIT 1")
            .param("id", conversationId).query(Long::class.javaObjectType).optional().getOrNull()

    fun context(conversationId: Long, anchorId: Long, reportedId: Long?): List<ReportContextMessage> {
        val slice = if (reportedId == null) {
            """
            SELECT * FROM messages WHERE conversation_id = :conversationId AND id <= :anchorId
            ORDER BY created_at DESC, id DESC LIMIT 5
            """.trimIndent()
        } else {
            """
            (SELECT * FROM messages WHERE conversation_id = :conversationId AND id <= :reportedId
             ORDER BY created_at DESC, id DESC LIMIT 3)
            UNION ALL
            (SELECT * FROM messages WHERE conversation_id = :conversationId AND id > :reportedId AND id <= :anchorId
             ORDER BY created_at ASC, id ASC LIMIT 2)
            """.trimIndent()
        }
        val query = jdbc.sql(
            """
            SELECT s.*, t.customer_id FROM ($slice) s
            JOIN conversations c ON c.id = s.conversation_id
            JOIN task_applications a ON a.id = c.application_id
            JOIN tasks t ON t.id = a.task_id
            ORDER BY s.created_at, s.id
            """.trimIndent(),
        ).param("conversationId", conversationId).param("anchorId", anchorId)
        if (reportedId != null) query.param("reportedId", reportedId)
        return query.query { row, _ ->
            ReportContextMessage(
                row.getLong("id"),
                if (row.getLong("sender_id") == row.getLong("customer_id")) UserRole.CUSTOMER else UserRole.FREELANCER,
                row.getString("body"), row.instant("created_at"), row.getLong("id") == reportedId,
            )
        }.list()
    }

    private fun ResultSet.report(): ReportResponse {
        val target = ReportTargetType.entries.first { longOrNull(it.column) != null }
        return ReportResponse(
            getLong("id"), target, getLong(target.column),
            ReportCategory.valueOf(getString("category")), getString("description"), ReportStatus.valueOf(getString("status")),
            getString("response"), instant("created_at"), instant("updated_at"),
        )
    }

    private fun ResultSet.longOrNull(name: String): Long? = getObject(name, Long::class.javaObjectType)
    private fun ResultSet.instant(name: String) = getObject(name, OffsetDateTime::class.java).toInstant()
}
