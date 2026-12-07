package com.freelanceplatform.backend.report

import com.freelanceplatform.backend.message.ConversationRepository
import com.freelanceplatform.backend.review.ReviewRepository
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException

@Service
class ReportService(
    private val reports: ReportRepository,
    private val conversations: ConversationRepository,
    private val reviews: ReviewRepository,
    @Value("\${app.reports.hourly-limit}") private val hourlyLimit: Int,
) {
    init { require(hourlyLimit > 0) { "Report limit must be positive." } }

    @Transactional
    fun create(actorId: Long, request: CreateReportRequest): ReportResponse {
        val description = required(request.description, "описание обращения")
        val id = request.targetId
        if (id < 1) unavailable()
        val anchor = when (request.targetType) {
            ReportTargetType.TASK -> {
                if (!reports.canReportTask(id, actorId)) unavailable()
                null
            }
            ReportTargetType.USER -> {
                if (!reports.canReportUser(id, actorId)) unavailable()
                null
            }
            ReportTargetType.REVIEW -> {
                if (!reports.canReportReview(id, actorId)) unavailable()
                null
            }
            ReportTargetType.CONVERSATION, ReportTargetType.MESSAGE -> {
                val conversationId = if (request.targetType == ReportTargetType.MESSAGE) reports.messageConversation(id) ?: unavailable() else id
                if (!conversations.isParticipant(conversationId, actorId)) unavailable()
                reports.latestMessage(conversationId)
            }
        }
        reports.lockReporter(actorId)
        if (reports.reachedLimit(actorId, hourlyLimit)) {
            throw ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Слишком много обращений. Попробуйте позже.")
        }
        return reports.insert(actorId, request.copy(description = description), anchor)
    }

    @Transactional(readOnly = true)
    fun mine(actorId: Long, before: Long?): ReportPage =
        reports.list(actorId, null, null, cursor(before), PAGE_SIZE)

    @Transactional(readOnly = true)
    fun queue(actorId: Long, status: ReportStatus?, category: ReportCategory?, before: Long?): ReportPage {
        requireOperator(actorId)
        return reports.list(null, status, category, cursor(before), PAGE_SIZE)
    }

    @Transactional(readOnly = true)
    fun detail(actorId: Long, id: Long): OperatorReport {
        requireOperator(actorId)
        val stored = reports.find(id) ?: unavailable()
        val report = stored.report
        val review = if (report.targetType == ReportTargetType.REVIEW) reviews.find(report.targetId) else null
        val task = if (report.targetType == ReportTargetType.TASK) reports.reportedTask(report.targetId) else null
        return OperatorReport(report, stored.revision, stored.notes, review, task, reports.actions(id))
    }

    @Transactional
    fun update(actorId: Long, id: Long, request: UpdateReportRequest) {
        requireOperator(actorId)
        val current = reports.find(id, locked = true) ?: unavailable()
        if (current.revision != request.expectedRevision) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "Обращение уже обновили. Загрузите текущую версию.")
        }
        val update = request.copy(response = text(request.response, "ответ"), operatorNotes = text(request.operatorNotes, "заметка"))
        if (update.status == current.report.status && update.response == current.report.response && update.operatorNotes == current.notes) return
        reports.update(id, update)
        val detail = if (update.status != current.report.status) "${current.report.status} → ${update.status}" else null
        reports.record(id, actorId, ModerationKind.REPORT_UPDATED, detail)
    }

    @Transactional
    fun context(actorId: Long, reportId: Long): List<ReportContextMessage> {
        requireOperator(actorId)
        val stored = reports.find(reportId) ?: unavailable()
        val target = stored.report
        val messageId = target.targetId.takeIf { target.targetType == ReportTargetType.MESSAGE }
        val conversationId = when (target.targetType) {
            ReportTargetType.CONVERSATION -> target.targetId
            ReportTargetType.MESSAGE -> reports.messageConversation(target.targetId) ?: unavailable()
            else -> unavailable()
        }
        reports.record(reportId, actorId, ModerationKind.CONTEXT_VIEWED)
        val anchor = stored.anchorId ?: return emptyList()
        return reports.context(conversationId, anchor, messageId)
    }

    @Transactional
    fun hideReview(actorId: Long, reportId: Long, request: HideReviewRequest) {
        requireOperator(actorId)
        val report = reports.find(reportId)?.report ?: unavailable()
        if (report.targetType != ReportTargetType.REVIEW) unavailable()
        val reason = required(request.reason, "причина скрытия")
        if (reviews.hide(report.targetId, actorId)) reports.record(reportId, actorId, ModerationKind.REVIEW_HIDDEN, reason)
    }

    private fun requireOperator(actorId: Long) {
        if (!reports.isOperator(actorId)) throw ResponseStatusException(HttpStatus.FORBIDDEN, "Раздел доступен оператору.")
    }

    private fun cursor(before: Long?): Long {
        if (before != null && before < 1) invalid("Недействительный указатель страницы.")
        return before ?: Long.MAX_VALUE
    }

    private fun required(value: String, field: String): String = text(value, field) ?: invalid("Заполните поле «$field».")

    private fun text(value: String?, field: String): String? {
        val trimmed = value?.trim()?.takeIf(String::isNotEmpty) ?: return null
        if ('\u0000' in trimmed || trimmed.codePointCount(0, trimmed.length) > 3000) invalid("В поле «$field» допустимо до 3000 символов.")
        return trimmed
    }

    private fun unavailable(): Nothing = throw ResponseStatusException(HttpStatus.NOT_FOUND, "Объект обращения недоступен.")
    private fun invalid(message: String): Nothing = throw ResponseStatusException(HttpStatus.BAD_REQUEST, message)

    private companion object { const val PAGE_SIZE = 30 }
}
