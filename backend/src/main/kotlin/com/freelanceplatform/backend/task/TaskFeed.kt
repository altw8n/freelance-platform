package com.freelanceplatform.backend.task

import java.time.Instant
import java.time.format.DateTimeParseException

enum class BudgetFilter { KNOWN, UNKNOWN }

data class TaskFeedResponse(val items: List<TaskResponse>, val nextCursor: String?)

internal data class TaskFeedCursor(val publishedAt: Instant, val id: Long) {
    companion object {
        private val latestCursorDate = Instant.parse("9999-12-31T23:59:59Z")

        fun parse(cursor: String?): TaskFeedCursor? {
            if (cursor == null) return null
            val date = cursor.substringBefore('~')
            val id = cursor.substringAfter('~', "").toLongOrNull()?.takeIf { it > 0 }
                ?: throw IllegalArgumentException("Недействительный указатель страницы.")
            return try {
                val publishedAt = Instant.parse(date)
                require(publishedAt in Instant.EPOCH..latestCursorDate) { "Недействительный указатель страницы." }
                TaskFeedCursor(publishedAt, id)
            } catch (_: DateTimeParseException) {
                throw IllegalArgumentException("Недействительный указатель страницы.")
            }
        }

        fun encode(task: Task): String =
            "${task.publishedAt ?: Instant.EPOCH}~${checkNotNull(task.id)}"
    }
}
