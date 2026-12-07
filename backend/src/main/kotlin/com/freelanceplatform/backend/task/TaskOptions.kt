package com.freelanceplatform.backend.task

import java.math.BigDecimal

enum class TaskCategory { WEBSITES, BOTS, AUTOMATION }
enum class ExperienceLevel { ENTRY, INTERMEDIATE, EXPERT }

data class TaskOptionsRequest(
    val category: TaskCategory? = null,
    val experienceLevel: ExperienceLevel? = null,
    val estimatedDays: BigDecimal? = null,
) {
    fun days(): Int? = wholeNumber(estimatedDays).also {
        require(it == null || it in 1..3650) { "Укажите срок от 1 до 3650 дней." }
    }
}
