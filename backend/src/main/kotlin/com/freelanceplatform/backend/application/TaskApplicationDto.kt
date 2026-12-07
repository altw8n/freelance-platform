package com.freelanceplatform.backend.application

import com.freelanceplatform.backend.profile.FreelancerProfileResponse
import com.freelanceplatform.backend.task.PricingType
import com.freelanceplatform.backend.task.TaskStatus
import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.Digits
import jakarta.validation.constraints.Positive
import java.math.BigDecimal
import java.time.Instant

enum class TaskApplicationState {
    AVAILABLE,
    PROFILE_REQUIRED,
    SENT,
    SELECTED,
    NOT_SELECTED,
    WITHDRAWN,
    DECLINED,
    CLOSED,
}

internal enum class ApplicationClosureReason { WITHDRAWN, DECLINED }

internal data class ApplicationIdentity(val id: Long, val closureReason: ApplicationClosureReason?) {
    fun state(taskStatus: TaskStatus, selectedId: Long?): TaskApplicationState = when {
        closureReason == ApplicationClosureReason.WITHDRAWN -> TaskApplicationState.WITHDRAWN
        closureReason == ApplicationClosureReason.DECLINED -> TaskApplicationState.DECLINED
        taskStatus == TaskStatus.CANCELLED -> TaskApplicationState.CLOSED
        selectedId == id -> TaskApplicationState.SELECTED
        selectedId != null -> TaskApplicationState.NOT_SELECTED
        taskStatus == TaskStatus.OPEN -> TaskApplicationState.SENT
        else -> TaskApplicationState.CLOSED
    }
}

data class CreateTaskApplicationRequest(
    @field:Positive
    @field:Digits(integer = 10, fraction = 0)
    @field:DecimalMax("2147483647")
    val price: BigDecimal,

    @field:Positive
    @field:Digits(integer = 4, fraction = 0)
    @field:DecimalMax("3650")
    val durationDays: BigDecimal? = null,

    val terms: String,
    val pricingType: PricingType,
    val expectedTaskVersion: Int? = null,
)

data class TaskApplicationResponse(
    val id: Long,
    val freelancerId: Long,
    val price: Int,
    val pricingType: PricingType,
    val durationDays: Int?,
    val terms: String,
    val createdAt: Instant?,
    val profile: FreelancerProfileResponse,
    val selected: Boolean,
    val state: TaskApplicationState,
    val conversationId: Long?,
)

data class MyTaskApplicationResponse(
    val id: Long,
    val taskId: Long,
    val taskTitle: String?,
    val taskStatus: TaskStatus,
    val price: Int,
    val pricingType: PricingType,
    val durationDays: Int?,
    val terms: String,
    val createdAt: Instant?,
    val state: TaskApplicationState,
    val canWithdraw: Boolean,
    val conversationId: Long?,
)

internal fun canWithdrawApplication(state: TaskApplicationState, taskStatus: TaskStatus): Boolean =
    (state == TaskApplicationState.SENT || state == TaskApplicationState.NOT_SELECTED) &&
        taskStatus != TaskStatus.COMPLETED
