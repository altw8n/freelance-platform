package com.freelanceplatform.backend.agreement

import com.freelanceplatform.backend.account.UserRole
import com.freelanceplatform.backend.task.PricingType
import com.freelanceplatform.backend.task.TaskStatus
import java.math.BigDecimal
import java.time.Instant

data class ProposeTermsRequest(
    val expectedVersionId: Long,
    val scope: String,
    val exclusions: String? = null,
    val pricingType: PricingType,
    val price: BigDecimal,
    val estimatedHours: BigDecimal? = null,
    val hourLimit: BigDecimal? = null,
    val durationDays: BigDecimal,
    val acceptanceCriteria: String,
    val materials: String? = null,
    val additionalExpenses: String? = null,
    val revisionPolicy: String? = null,
)

data class RefuseAgreementRequest(val expectedVersionId: Long, val reason: String)

data class TermsContent(
    val scope: String?,
    val exclusions: String?,
    val pricingType: PricingType,
    val price: Int,
    val estimatedHours: Int?,
    val hourLimit: Int?,
    val durationDays: Int?,
    val acceptanceCriteria: String?,
    val materials: String?,
    val additionalExpenses: String?,
    val revisionPolicy: String?,
)

data class TermsVersion(
    val id: Long,
    val number: Int,
    val author: UserRole,
    val createdAt: Instant,
    val terms: TermsContent,
    val customerAcceptedAt: Instant?,
    val freelancerAcceptedAt: Instant?,
)

data class AgreementSummary(
    val id: Long,
    val freelancerName: String,
    val createdAt: Instant,
    val archivedAt: Instant?,
)

data class AgreementList(val taskTitle: String?, val attempts: List<AgreementSummary>)

data class AgreementDetails(
    val attempt: AgreementSummary,
    val taskStatus: TaskStatus,
    val myRole: UserRole,
    val versions: List<TermsVersion>,
    val acceptedVersionId: Long?,
    val startedAt: Instant?,
    val dueAt: Instant?,
    val archivedBy: UserRole?,
    val archiveReason: String?,
    val cancellationPending: Boolean,
)

internal data class AgreementAttempt(
    val summary: AgreementSummary,
    val applicationId: Long,
    val customerId: Long,
    val freelancerId: Long,
    val acceptedVersionId: Long?,
    val startedAt: Instant?,
    val archivedBy: Long?,
    val archiveReason: String?,
) {
    fun roleOf(userId: Long): UserRole = if (userId == customerId) UserRole.CUSTOMER else UserRole.FREELANCER
}
