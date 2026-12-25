package com.freelanceplatform.backend.order

import com.freelanceplatform.backend.account.UserRole
import com.freelanceplatform.backend.common.JpaNativeQueries
import com.freelanceplatform.backend.common.instantOrNull
import com.freelanceplatform.backend.common.int
import com.freelanceplatform.backend.common.long
import com.freelanceplatform.backend.common.longOrNull
import com.freelanceplatform.backend.common.string
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EntityManager
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.persistence.Tuple
import java.util.UUID
import org.springframework.stereotype.Repository

@Entity
@Table(name = "order_submissions")
class OrderSubmissionEntity(
    @field:Column(name = "attempt_id") val attemptId: Long,
    @field:Column(name = "terms_version_id") val termsVersionId: Long,
    @field:Column(name = "author_id") val authorId: Long,
    @field:Column(name = "client_request_id") val clientRequestId: UUID,
    val description: String,
    @field:Column(name = "result_url") val resultUrl: String?,
) {
    @field:Id @field:GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null
        protected set
}

@Entity
@Table(name = "order_review_decisions")
class OrderReviewDecisionEntity(
    @field:Id @field:Column(name = "submission_id") val submissionId: Long,
    @field:Column(name = "author_id") val authorId: Long,
    @field:Enumerated(EnumType.STRING) val decision: ReviewDecision,
    val reason: String?,
)

@Entity
@Table(name = "order_cancellation_requests")
class OrderCancellationEntity(
    @field:Column(name = "attempt_id") val attemptId: Long,
    @field:Column(name = "initiator_id") val initiatorId: Long,
    @field:Column(name = "client_request_id") val clientRequestId: UUID,
    val reason: String,
) {
    @field:Id @field:GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null
        protected set
}

@Entity
@Table(name = "order_events")
class OrderEventEntity(
    @field:Column(name = "task_id") val taskId: Long,
    @field:Column(name = "attempt_id") val attemptId: Long?,
    @field:Column(name = "actor_id") val actorId: Long,
    @field:Enumerated(EnumType.STRING) val kind: OrderEventKind,
) {
    @field:Id @field:GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null
        protected set
}

@Repository
class OrderRepository(private val sql: JpaNativeQueries, private val entityManager: EntityManager) {
    private val submissionsQuery = """
        SELECT s.*, v.version_number, r.decision, r.reason AS review_reason, r.created_at AS reviewed_at
        FROM order_submissions s JOIN terms_versions v ON v.id = s.terms_version_id
        LEFT JOIN order_review_decisions r ON r.submission_id = s.id WHERE s.attempt_id = :attemptId
    """.trimIndent()

    fun submissions(attemptId: Long): List<OrderSubmission> =
        sql.rows("$submissionsQuery ORDER BY s.id DESC", mapOf("attemptId" to attemptId)).map { it.submission() }
    fun latestSubmission(attemptId: Long): Long? =
        (sql.scalar("SELECT id FROM order_submissions WHERE attempt_id = :attemptId ORDER BY id DESC LIMIT 1", mapOf("attemptId" to attemptId)) as Number?)?.toLong()
    fun submission(attemptId: Long, submissionId: Long): OrderSubmission? =
        sql.rows("$submissionsQuery AND s.id = :id", mapOf("attemptId" to attemptId, "id" to submissionId)).singleOrNull()?.submission()
    fun submittedWithKey(attemptId: Long, key: UUID): OrderSubmission? =
        sql.rows("$submissionsQuery AND s.client_request_id = :key", mapOf("attemptId" to attemptId, "key" to key)).singleOrNull()?.submission()

    fun submit(attemptId: Long, actorId: Long, request: SubmitResultRequest): Long {
        val submission = OrderSubmissionEntity(attemptId, request.expectedTermsVersionId, actorId, request.clientRequestId, request.description, request.resultUrl)
        entityManager.persist(submission)
        return checkNotNull(submission.id)
    }
    fun review(submissionId: Long, actorId: Long, decision: ReviewDecision, reason: String?) {
        entityManager.persist(OrderReviewDecisionEntity(submissionId, actorId, decision, reason))
    }
    fun hasPendingCancellation(attemptId: Long): Boolean =
        sql.scalar("SELECT EXISTS (SELECT 1 FROM order_cancellation_requests WHERE attempt_id = :id AND status = 'PENDING')", mapOf("id" to attemptId)) as Boolean
    fun cancellations(attemptId: Long, customerId: Long): List<CancellationRequest> =
        sql.rows("SELECT * FROM order_cancellation_requests WHERE attempt_id = :id ORDER BY id DESC", mapOf("id" to attemptId)).map { it.cancellation(customerId) }
    fun cancellation(attemptId: Long, id: Long): StoredCancellation? =
        sql.rows("SELECT * FROM order_cancellation_requests WHERE attempt_id = :attemptId AND id = :id", mapOf("attemptId" to attemptId, "id" to id)).singleOrNull()?.storedCancellation()
    fun cancellationWithKey(attemptId: Long, actorId: Long, key: UUID): StoredCancellation? =
        sql.rows("SELECT * FROM order_cancellation_requests WHERE attempt_id = :attemptId AND initiator_id = :actorId AND client_request_id = :key", mapOf("attemptId" to attemptId, "actorId" to actorId, "key" to key)).singleOrNull()?.storedCancellation()
    fun requestCancellation(attemptId: Long, actorId: Long, key: UUID, reason: String): Long {
        val cancellation = OrderCancellationEntity(attemptId, actorId, key, reason)
        entityManager.persist(cancellation)
        return checkNotNull(cancellation.id)
    }
    fun decideCancellation(id: Long, actorId: Long, status: CancellationStatus) {
        sql.update("UPDATE order_cancellation_requests SET status = :status, decided_at = clock_timestamp(), decided_by = :actorId WHERE id = :id AND status = 'PENDING'", mapOf("id" to id, "actorId" to actorId, "status" to status.name))
    }
    fun record(taskId: Long, attemptId: Long?, actorId: Long, kind: OrderEventKind) {
        entityManager.persist(OrderEventEntity(taskId, attemptId, actorId, kind))
    }
    fun history(taskId: Long, customerId: Long, actorId: Long): List<OrderEvent> = sql.rows(
        """SELECT e.* FROM order_events e LEFT JOIN agreement_attempts ag ON ag.id = e.attempt_id
           LEFT JOIN task_applications a ON a.id = ag.application_id WHERE e.task_id = :taskId AND
           (:actorId = :customerId OR a.freelancer_id = :actorId OR e.kind = 'PUBLISHED')
           ORDER BY e.created_at DESC, e.id DESC""",
        mapOf("taskId" to taskId, "customerId" to customerId, "actorId" to actorId),
    ).map {
        OrderEvent(it.long("id"), OrderEventKind.valueOf(checkNotNull(it.string("kind"))),
            if (it.long("actor_id") == customerId) UserRole.CUSTOMER else UserRole.FREELANCER, checkNotNull(it.instantOrNull("created_at")))
    }

    private fun Tuple.submission() = OrderSubmission(
        long("id"), long("terms_version_id"), int("version_number"), checkNotNull(string("description")), string("result_url"),
        checkNotNull(instantOrNull("created_at")), string("decision")?.let {
            ResultReview(ReviewDecision.valueOf(it), string("review_reason"), checkNotNull(instantOrNull("reviewed_at")))
        },
    )
    private fun Tuple.cancellation(customerId: Long) = CancellationRequest(
        long("id"), if (long("initiator_id") == customerId) UserRole.CUSTOMER else UserRole.FREELANCER,
        checkNotNull(string("reason")), CancellationStatus.valueOf(checkNotNull(string("status"))),
        checkNotNull(instantOrNull("created_at")), instantOrNull("decided_at"),
    )
    private fun Tuple.storedCancellation() = StoredCancellation(
        long("id"), long("initiator_id"), checkNotNull(string("reason")),
        CancellationStatus.valueOf(checkNotNull(string("status"))), longOrNull("decided_by"),
    )
}

data class StoredCancellation(val id: Long, val initiatorId: Long, val reason: String, val status: CancellationStatus, val decidedBy: Long?)
