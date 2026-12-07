package com.freelanceplatform.backend.message

import com.freelanceplatform.backend.application.TaskApplicationRepository
import com.freelanceplatform.backend.application.TaskApplicationState
import com.freelanceplatform.backend.task.TaskRepository
import org.springframework.beans.factory.annotation.Value
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException

@Service
class ConversationService(
    private val conversations: ConversationRepository,
    private val tasks: TaskRepository,
    private val applications: TaskApplicationRepository,
    @Value("\${app.messages.rate-limit-count}") private val rateLimit: Int,
    @Value("\${app.messages.rate-limit-window-seconds}") private val rateWindow: Int,
) {
    init {
        require(rateLimit > 0 && rateWindow > 0) { "Message rate limit values must be positive." }
    }

    @Transactional
    fun open(taskId: Long, applicationId: Long, customerId: Long): ConversationLink {
        val task = tasks.findByIdAndCustomerId(taskId, customerId) ?: unavailable()
        val offer = applications.findById(taskId, applicationId) ?: unavailable()
        conversations.findId(offer.id)?.let { return ConversationLink(it) }
        if (offer.state(task.status, task.selectedApplicationId) != TaskApplicationState.SENT) {
            throw ResponseStatusException(HttpStatus.CONFLICT, "По этому отклику больше нельзя открыть новый диалог.")
        }
        return ConversationLink(conversations.open(offer.id))
    }

    @Transactional(readOnly = true)
    fun list(userId: Long): List<ConversationResponse> = conversations.list(userId)

    @Transactional(readOnly = true)
    fun detail(id: Long, userId: Long): ConversationResponse =
        conversations.findForParticipant(id, userId) ?: unavailable()

    @Transactional(readOnly = true)
    fun history(id: Long, userId: Long, before: Long?, after: Long?, limit: Int): MessagePage {
        requireParticipant(id, userId)
        if ((before != null && after != null) || limit !in 1..50) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Укажите один курсор и размер страницы от 1 до 50.")
        }
        val cursorId = before ?: after?.takeUnless { it == 0L }
        val cursorTime = cursorId?.let {
            conversations.cursorTime(id, it)
                ?: throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Курсор истории недействителен.")
        }
        val newestFirst = after == null
        val rows = conversations.history(id, userId, cursorId, cursorTime, newestFirst, limit + 1)
        val page = rows.take(limit)
        return MessagePage(if (newestFirst) page.reversed() else page, rows.size > limit)
    }

    @Transactional
    fun send(id: Long, userId: Long, request: SendMessageRequest): MessageResponse {
        requireParticipant(id, userId)
        val body = request.body.trim()
        if (body.codePointCount(0, body.length) !in 1..5_000 || '\u0000' in body) {
            throw ResponseStatusException(HttpStatus.BAD_REQUEST, "Введите текст сообщения от 1 до 5000 символов.")
        }
        conversations.lockSender(userId)
        conversations.findSent(id, userId, request.clientMessageId)?.let {
            if (it.body == body) return it
            throw ResponseStatusException(HttpStatus.CONFLICT, "Этот ключ уже использован для другого сообщения.")
        }
        if (conversations.reachedLimit(userId, rateWindow, rateLimit)) {
            throw MessageRateLimitException(rateWindow)
        }
        return conversations.send(id, userId, request.clientMessageId, body)
    }

    private fun requireParticipant(id: Long, userId: Long) {
        if (!conversations.isParticipant(id, userId)) unavailable()
    }

    private fun unavailable(): Nothing =
        throw ResponseStatusException(HttpStatus.NOT_FOUND, "Диалог недоступен.")
}

internal class MessageRateLimitException(val retryAfterSeconds: Int) : RuntimeException()
