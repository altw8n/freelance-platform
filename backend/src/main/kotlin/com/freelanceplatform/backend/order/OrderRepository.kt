package com.freelanceplatform.backend.order

import com.freelanceplatform.backend.account.UserRole
import java.sql.ResultSet
import java.sql.Types
import java.time.OffsetDateTime
import java.util.UUID
import kotlin.jvm.optionals.getOrNull
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Repository

@Repository
class OrderRepository(private val jdbc: JdbcClient) {
    private val submissionsQuery = """
        SELECT s.*, v.version_number, r.decision, r.reason AS review_reason, r.created_at AS reviewed_at
        FROM order_submissions s
        JOIN terms_versions v ON v.id = s.terms_version_id
        LEFT JOIN order_review_decisions r ON r.submission_id = s.id
        WHERE s.attempt_id = :attemptId
    """.trimIndent()

    fun submissions(attemptId: Long): List<OrderSubmission> =
        jdbc.sql("$submissionsQuery ORDER BY s.id DESC").param("attemptId", attemptId)
            .query { row, _ -> row.submission() }.list()

    fun latestSubmission(attemptId: Long): Long? =
        jdbc.sql("SELECT id FROM order_submissions WHERE attempt_id = :attemptId ORDER BY id DESC LIMIT 1")
            .param("attemptId", attemptId).query(Long::class.javaObjectType).optional().getOrNull()

    fun submission(attemptId: Long, submissionId: Long): OrderSubmission? =
        jdbc.sql("$submissionsQuery AND s.id = :id").param("attemptId", attemptId).param("id", submissionId)
            .query { row, _ -> row.submission() }.optional().getOrNull()

    fun submittedWithKey(attemptId: Long, key: UUID): OrderSubmission? =
        jdbc.sql("$submissionsQuery AND s.client_request_id = :key").param("attemptId", attemptId).param("key", key)
            .query { row, _ -> row.submission() }.optional().getOrNull()

    fun submit(attemptId: Long, actorId: Long, request: SubmitResultRequest): Long =
        jdbc.sql(
            """
            INSERT INTO order_submissions (attempt_id, terms_version_id, author_id, client_request_id, description, result_url)
            VALUES (:attemptId, :versionId, :actorId, :key, :description, :url) RETURNING id
            """.trimIndent(),
        ).param("attemptId", attemptId).param("versionId", request.expectedTermsVersionId)
            .param("actorId", actorId).param("key", request.clientRequestId).param("description", request.description)
            .param("url", request.resultUrl, Types.VARCHAR).query(Long::class.javaObjectType).single()

    fun review(submissionId: Long, actorId: Long, decision: ReviewDecision, reason: String?) {
        jdbc.sql(
            """
            INSERT INTO order_review_decisions (submission_id, author_id, decision, reason)
            VALUES (:submissionId, :actorId, :decision, :reason)
            """.trimIndent(),
        ).param("submissionId", submissionId).param("actorId", actorId).param("decision", decision.name)
            .param("reason", reason, Types.VARCHAR).update()
    }

    fun hasPendingCancellation(attemptId: Long): Boolean =
        jdbc.sql("SELECT EXISTS (SELECT 1 FROM order_cancellation_requests WHERE attempt_id = :id AND status = 'PENDING')")
            .param("id", attemptId).query(Boolean::class.javaObjectType).single()

    fun cancellations(attemptId: Long, customerId: Long): List<CancellationRequest> =
        jdbc.sql("SELECT * FROM order_cancellation_requests WHERE attempt_id = :id ORDER BY id DESC")
            .param("id", attemptId).query { row, _ -> row.cancellation(customerId) }.list()

    fun cancellation(attemptId: Long, id: Long): StoredCancellation? =
        jdbc.sql("SELECT * FROM order_cancellation_requests WHERE attempt_id = :attemptId AND id = :id")
            .param("attemptId", attemptId).param("id", id).query { row, _ -> row.storedCancellation() }.optional().getOrNull()

    fun cancellationWithKey(attemptId: Long, actorId: Long, key: UUID): StoredCancellation? =
        jdbc.sql(
            """
            SELECT * FROM order_cancellation_requests
            WHERE attempt_id = :attemptId AND initiator_id = :actorId AND client_request_id = :key
            """.trimIndent(),
        ).param("attemptId", attemptId).param("actorId", actorId).param("key", key)
            .query { row, _ -> row.storedCancellation() }.optional().getOrNull()

    fun requestCancellation(attemptId: Long, actorId: Long, key: UUID, reason: String): Long =
        jdbc.sql(
            """
            INSERT INTO order_cancellation_requests (attempt_id, initiator_id, client_request_id, reason)
            VALUES (:attemptId, :actorId, :key, :reason) RETURNING id
            """.trimIndent(),
        ).param("attemptId", attemptId).param("actorId", actorId).param("key", key).param("reason", reason)
            .query(Long::class.javaObjectType).single()

    fun decideCancellation(id: Long, actorId: Long, status: CancellationStatus) {
        jdbc.sql(
            """
            UPDATE order_cancellation_requests SET status = :status, decided_at = clock_timestamp(), decided_by = :actorId
            WHERE id = :id AND status = 'PENDING'
            """.trimIndent(),
        ).param("id", id).param("actorId", actorId).param("status", status.name).update()
    }

    fun record(taskId: Long, attemptId: Long?, actorId: Long, kind: OrderEventKind) {
        jdbc.sql(
            "INSERT INTO order_events (task_id, attempt_id, actor_id, kind) VALUES (:taskId, :attemptId, :actorId, :kind)",
        ).param("taskId", taskId).param("attemptId", attemptId, Types.BIGINT)
            .param("actorId", actorId).param("kind", kind.name).update()
    }

    fun history(taskId: Long, customerId: Long, actorId: Long): List<OrderEvent> =
        jdbc.sql(
            """
            SELECT e.* FROM order_events e
            LEFT JOIN agreement_attempts ag ON ag.id = e.attempt_id
            LEFT JOIN task_applications a ON a.id = ag.application_id
            WHERE e.task_id = :taskId AND (
                :actorId = :customerId OR a.freelancer_id = :actorId OR e.kind = 'PUBLISHED'
            )
            ORDER BY e.created_at DESC, e.id DESC
            """.trimIndent(),
        ).param("taskId", taskId).param("customerId", customerId).param("actorId", actorId)
            .query { row, _ ->
                OrderEvent(
                    row.getLong("id"), OrderEventKind.valueOf(row.getString("kind")),
                    if (row.getLong("actor_id") == customerId) UserRole.CUSTOMER else UserRole.FREELANCER,
                    checkNotNull(row.instant("created_at")),
                )
            }.list()

    private fun ResultSet.submission() = OrderSubmission(
        id = getLong("id"),
        termsVersionId = getLong("terms_version_id"),
        termsVersionNumber = getInt("version_number"),
        description = getString("description"),
        resultUrl = getString("result_url"),
        createdAt = checkNotNull(instant("created_at")),
        review = getString("decision")?.let {
            ResultReview(ReviewDecision.valueOf(it), getString("review_reason"), checkNotNull(instant("reviewed_at")))
        },
    )

    private fun ResultSet.cancellation(customerId: Long) = CancellationRequest(
        id = getLong("id"),
        initiatedBy = if (getLong("initiator_id") == customerId) UserRole.CUSTOMER else UserRole.FREELANCER,
        reason = getString("reason"),
        status = CancellationStatus.valueOf(getString("status")),
        createdAt = checkNotNull(instant("created_at")),
        decidedAt = instant("decided_at"),
    )

    private fun ResultSet.storedCancellation() = StoredCancellation(
        getLong("id"), getLong("initiator_id"), getString("reason"),
        CancellationStatus.valueOf(getString("status")), getObject("decided_by", Long::class.javaObjectType),
    )

    private fun ResultSet.instant(name: String) = getObject(name, OffsetDateTime::class.java)?.toInstant()
}

data class StoredCancellation(
    val id: Long,
    val initiatorId: Long,
    val reason: String,
    val status: CancellationStatus,
    val decidedBy: Long?,
)
