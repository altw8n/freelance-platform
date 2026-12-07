package com.freelanceplatform.backend.order

import com.freelanceplatform.backend.account.UserRole
import com.freelanceplatform.backend.review.OrderReview
import com.freelanceplatform.backend.task.TaskStatus
import java.time.Instant
import java.util.UUID

enum class ReviewDecision { ACCEPTED, CHANGES_REQUESTED }
enum class CancellationStatus { PENDING, ACCEPTED, REJECTED, WITHDRAWN }
enum class CancellationAction { ACCEPT, REJECT, WITHDRAW }

enum class OrderEventKind {
    PUBLISHED, AGREEMENT_OPENED, TERMS_PROPOSED, TERMS_CONFIRMED, TERMS_REVOKED, WORK_STARTED, TERMS_APPLIED,
    AGREEMENT_REFUSED, RESULT_SUBMITTED, CHANGES_REQUESTED, RESULT_ACCEPTED,
    TASK_CANCELLED, CANCELLATION_REQUESTED, CANCELLATION_ACCEPTED, CANCELLATION_REJECTED, CANCELLATION_WITHDRAWN,
    REVIEW_PUBLISHED,
}

data class SubmitResultRequest(
    val clientRequestId: UUID,
    val expectedTermsVersionId: Long,
    val description: String,
    val resultUrl: String? = null,
    val expectedPreviousSubmissionId: Long? = null,
)

data class ReviewResultRequest(val decision: ReviewDecision, val reason: String? = null)
data class CancelTaskRequest(val expectedStatus: TaskStatus)

data class RequestCancellation(
    val clientRequestId: UUID,
    val expectedStatus: TaskStatus,
    val expectedTermsVersionId: Long,
    val expectedSubmissionId: Long? = null,
    val reason: String,
)

data class DecideCancellationRequest(val action: CancellationAction)

data class ResultReview(val decision: ReviewDecision, val reason: String?, val createdAt: Instant)

data class OrderSubmission(
    val id: Long,
    val termsVersionId: Long,
    val termsVersionNumber: Int,
    val description: String,
    val resultUrl: String?,
    val createdAt: Instant,
    val review: ResultReview?,
)

data class CancellationRequest(
    val id: Long,
    val initiatedBy: UserRole,
    val reason: String,
    val status: CancellationStatus,
    val createdAt: Instant,
    val decidedAt: Instant?,
)

data class OrderEvent(val id: Long, val kind: OrderEventKind, val actor: UserRole, val createdAt: Instant)

data class OrderWorkflow(
    val taskTitle: String?,
    val taskStatus: TaskStatus,
    val myRole: UserRole,
    val isCurrentParticipant: Boolean,
    val conversationId: Long?,
    val acceptedTermsVersionId: Long?,
    val acceptedTermsVersionNumber: Int?,
    val hasPendingTerms: Boolean,
    val submissions: List<OrderSubmission>,
    val cancellations: List<CancellationRequest>,
    val history: List<OrderEvent>,
    val review: OrderReview?,
)

data class OrderActionId(val id: Long)
