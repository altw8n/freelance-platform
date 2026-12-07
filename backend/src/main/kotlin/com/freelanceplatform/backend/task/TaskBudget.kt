package com.freelanceplatform.backend.task

import java.math.BigDecimal

enum class TaskBudgetType {
    UNSPECIFIED,
    FIXED,
    OPEN_TO_OFFERS,
    HOURLY_RANGE,
}

enum class PricingType { FIXED, HOURLY }

data class TaskBudget(
    val type: TaskBudgetType,
    val amount: Int? = null,
    val pricingType: PricingType = PricingType.FIXED,
    val hourlyMin: Int? = null,
    val hourlyMax: Int? = null,
) {
    init {
        val valid = when (pricingType) {
            PricingType.FIXED -> hourlyMin == null && hourlyMax == null && when (type) {
                TaskBudgetType.FIXED -> amount != null && amount > 0
                TaskBudgetType.UNSPECIFIED, TaskBudgetType.OPEN_TO_OFFERS -> amount == null
                TaskBudgetType.HOURLY_RANGE -> false
            }
            PricingType.HOURLY -> amount == null && when (type) {
                TaskBudgetType.HOURLY_RANGE -> hourlyMin != null && hourlyMin > 0 && hourlyMax != null && hourlyMax >= hourlyMin
                TaskBudgetType.OPEN_TO_OFFERS -> hourlyMin == null && hourlyMax == null
                TaskBudgetType.UNSPECIFIED -> (hourlyMin == null || hourlyMin > 0) &&
                    (hourlyMax == null || hourlyMax > 0) && (hourlyMin == null || hourlyMax == null)
                TaskBudgetType.FIXED -> false
            }
        }
        require(valid) { "Проверьте сумму бюджета или диапазон ставки. Используйте положительные целые рубли." }
    }
}

data class TaskBudgetRequest(
    val type: TaskBudgetType,
    val amount: BigDecimal? = null,
    val pricingType: PricingType = if (type == TaskBudgetType.HOURLY_RANGE) PricingType.HOURLY else PricingType.FIXED,
    val hourlyMin: BigDecimal? = null,
    val hourlyMax: BigDecimal? = null,
) {
    fun toBudget(): TaskBudget =
        TaskBudget(type, wholeNumber(amount), pricingType, wholeNumber(hourlyMin), wholeNumber(hourlyMax))
}

internal fun wholeNumber(value: BigDecimal?): Int? = try {
    value?.intValueExact()
} catch (_: ArithmeticException) {
    throw IllegalArgumentException("Укажите положительное целое число в допустимом диапазоне.")
}
