
package com.freelanceplatform.backend.application

import com.freelanceplatform.backend.profile.FreelancerProfileResponse
import com.freelanceplatform.backend.task.PricingType
import jakarta.validation.constraints.DecimalMax
import jakarta.validation.constraints.Digits
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Positive
import jakarta.validation.constraints.Size
import java.math.BigDecimal

enum class TaskApplicationState {
    AVAILABLE,
    PROFILE_REQUIRED,
    SENT,
    SELECTED,
    NOT_SELECTED,
    CLOSED,
}

data class CreateTaskApplicationRequest(
    @field:Positive
    @field:Digits(integer = 10, fraction = 0)
    @field:DecimalMax("2147483647")
    val price: BigDecimal,

    @field:Positive
    @field:Digits(integer = 10, fraction = 0)
    @field:DecimalMax("2147483647")
    val durationDays: BigDecimal,

    @field:NotBlank
    @field:Size(max = 2000)
    val terms: String,
    val pricingType: PricingType = PricingType.FIXED,
    val expectedTaskVersion: Int? = null,
)

data class TaskApplicationResponse(
    val id: Long,
    val freelancerId: Long,
    val price: Int,
    val pricingType: PricingType,
    val durationDays: Int,
    val terms: String,
    val profile: FreelancerProfileResponse,
    val selected: Boolean = false,
)
