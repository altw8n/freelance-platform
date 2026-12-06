package com.freelanceplatform.backend.task

import java.math.BigDecimal

enum class TaskBudgetType {
    UNSPECIFIED,
    FIXED,
    OPEN_TO_OFFERS,
}

data class TaskBudget(val type: TaskBudgetType, val amount: Int? = null) {
    init {
        require(if (type == TaskBudgetType.FIXED) amount != null && amount > 0 else amount == null) {
            "Invalid task budget"
        }
    }
}

data class TaskBudgetRequest(val type: TaskBudgetType, val amount: BigDecimal? = null) {
    fun toBudget(): TaskBudget {
        val wholeRubles = try {
            amount?.intValueExact()
        } catch (_: ArithmeticException) {
            throw IllegalArgumentException("Invalid task budget")
        }
        return TaskBudget(type, wholeRubles)
    }
}
