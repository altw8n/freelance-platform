package com.freelanceplatform.backend.report

import com.freelanceplatform.backend.account.UserRole
import com.freelanceplatform.backend.review.OrderReview
import java.time.Instant

enum class ReportTargetType(val column: String) {
    TASK("task_id"),
    CONVERSATION("conversation_id"),
    MESSAGE("message_id"),
    REVIEW("review_id"),
    USER("target_user_id"),
}

enum class ReportCategory { ABUSE, SPAM, MISLEADING, OTHER }
enum class ReportStatus { OPEN, IN_REVIEW, CLOSED }
enum class ModerationKind { REPORT_UPDATED, CONTEXT_VIEWED, REVIEW_HIDDEN }

data class CreateReportRequest(
    val targetType: ReportTargetType,
    val targetId: Long,
    val category: ReportCategory,
    val description: String,
)

data class ReportResponse(
    val id: Long,
    val targetType: ReportTargetType,
    val targetId: Long,
    val category: ReportCategory,
    val description: String,
    val status: ReportStatus,
    val response: String?,
    val createdAt: Instant,
    val updatedAt: Instant,
)

data class ReportPage(val items: List<ReportResponse>, val nextBefore: Long?)
data class UpdateReportRequest(
    val expectedRevision: Int,
    val status: ReportStatus,
    val response: String? = null,
    val operatorNotes: String? = null,
)
data class HideReviewRequest(val reason: String)
data class ModerationAction(val id: Long, val operatorId: Long, val kind: ModerationKind, val detail: String?, val createdAt: Instant)
data class ReportedTask(val title: String?, val description: String?)
data class OperatorReport(
    val report: ReportResponse,
    val revision: Int,
    val operatorNotes: String?,
    val review: OrderReview?,
    val task: ReportedTask?,
    val actions: List<ModerationAction>,
)
data class ReportContextMessage(
    val id: Long,
    val author: UserRole,
    val body: String,
    val createdAt: Instant,
    val reported: Boolean,
)

internal data class StoredReport(val report: ReportResponse, val revision: Int, val notes: String?, val anchorId: Long?)
