package com.freelanceplatform.backend.order

import com.freelanceplatform.backend.account.UserRole
import com.freelanceplatform.backend.agreement.AgreementAttempt
import com.freelanceplatform.backend.agreement.AgreementRepository
import com.freelanceplatform.backend.common.publicHttpsLink
import com.freelanceplatform.backend.message.ConversationRepository
import com.freelanceplatform.backend.review.ReviewRepository
import com.freelanceplatform.backend.task.Task
import com.freelanceplatform.backend.task.TaskRepository
import com.freelanceplatform.backend.task.TaskStatus
import org.springframework.data.repository.findByIdOrNull
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException

@Service
class OrderService(
    private val tasks: TaskRepository,
    private val agreements: AgreementRepository,
    private val orders: OrderRepository,
    private val conversations: ConversationRepository,
    private val reviews: ReviewRepository,
) {
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    fun workflow(taskId: Long, actorId: Long): OrderWorkflow {
        val task = tasks.findByIdOrNull(taskId) ?: unavailable()
        val role = if (task.customerId == actorId) UserRole.CUSTOMER else UserRole.FREELANCER
        val attempt = agreements.findCurrent(taskId, actorId)
        if (role == UserRole.FREELANCER && attempt == null && !agreements.isParticipant(taskId, actorId)) unavailable()
        val latest = attempt?.let { agreements.versions(it, latestOnly = true).single() }
        val acceptedId = attempt?.acceptedVersionId
        val acceptedNumber = acceptedId?.let(agreements::versionNumber)
        return OrderWorkflow(
            task.title, task.status, role, attempt != null,
            attempt?.applicationId?.let(conversations::findId),
            acceptedId, acceptedNumber,
            acceptedId != null && latest?.id != acceptedId,
            attempt?.let { orders.submissions(it.summary.id) }.orEmpty(),
            attempt?.let { orders.cancellations(it.summary.id, task.customerId) }.orEmpty(),
            orders.history(taskId, task.customerId, actorId),
            attempt?.let { reviews.findForTask(taskId) },
        )
    }

    @Transactional
    fun submit(taskId: Long, actorId: Long, request: SubmitResultRequest): OrderActionId {
        val (task, attempt) = lockOrder(taskId, actorId, UserRole.FREELANCER)
        val attemptId = attempt.summary.id
        val content = request.copy(
            description = requiredText(request.description, 5000, "результат работы"),
            resultUrl = publicHttpsLink(request.resultUrl),
        )
        orders.submittedWithKey(attemptId, content.clientRequestId)?.let {
            if (it.description != content.description || it.resultUrl != content.resultUrl ||
                it.termsVersionId != content.expectedTermsVersionId
            ) conflict("Эта отправка уже была сохранена с другими данными.")
            return OrderActionId(it.id)
        }
        if (task.status != TaskStatus.IN_PROGRESS) conflict("Результат можно сдать, пока заказ в работе.")
        requireNoCancellation(attemptId)
        if (attempt.acceptedVersionId != request.expectedTermsVersionId) {
            conflict("Действующие условия изменились. Проверьте их перед сдачей результата.")
        }
        if (orders.latestSubmission(attemptId) != request.expectedPreviousSubmissionId) {
            conflict("История сдачи изменилась. Проверьте последний результат.")
        }
        val id = orders.submit(attemptId, actorId, content)
        task.submitForReview()
        orders.record(taskId, attemptId, actorId, OrderEventKind.RESULT_SUBMITTED)
        return OrderActionId(id)
    }

    @Transactional
    fun review(taskId: Long, submissionId: Long, actorId: Long, request: ReviewResultRequest) {
        val (task, attempt) = lockOrder(taskId, actorId, UserRole.CUSTOMER)
        val attemptId = attempt.summary.id
        val submission = orders.submission(attemptId, submissionId) ?: unavailable()
        val reason = when (request.decision) {
            ReviewDecision.CHANGES_REQUESTED -> requiredText(request.reason, 3000, "пояснение к исправлениям")
            ReviewDecision.ACCEPTED -> {
                if (!request.reason.isNullOrBlank()) invalid("Для принятия результата пояснение не требуется.")
                null
            }
        }
        submission.review?.let {
            if (it.decision != request.decision || it.reason != reason) conflict("По этой сдаче уже принято решение.")
            return
        }
        if (task.status != TaskStatus.REVIEW || orders.latestSubmission(attemptId) != submissionId) {
            conflict("Результат изменился. Откройте актуальную сдачу.")
        }
        requireNoCancellation(attemptId)
        orders.review(submissionId, actorId, request.decision, reason)
        val accepted = request.decision == ReviewDecision.ACCEPTED
        task.resolveReview(accepted)
        orders.record(taskId, attemptId, actorId, if (accepted) OrderEventKind.RESULT_ACCEPTED else OrderEventKind.CHANGES_REQUESTED)
    }

    @Transactional
    fun cancelEarly(taskId: Long, actorId: Long, request: CancelTaskRequest) {
        val task = tasks.findByIdAndCustomerId(taskId, actorId) ?: unavailable()
        if (request.expectedStatus !in earlyStatuses) invalid("Для этой отмены задача должна быть черновиком или открытой.")
        if (task.status == TaskStatus.CANCELLED && task.selectedApplicationId == null) return
        if (task.status != request.expectedStatus) conflict("Статус задачи изменился. Обновите страницу.")
        task.cancel()
        orders.record(taskId, null, actorId, OrderEventKind.TASK_CANCELLED)
    }

    @Transactional
    fun requestCancellation(taskId: Long, actorId: Long, request: RequestCancellation): OrderActionId {
        val (task, attempt) = lockOrder(taskId, actorId)
        val attemptId = attempt.summary.id
        val reason = requiredText(request.reason, 3000, "причина отмены")
        orders.cancellationWithKey(attemptId, actorId, request.clientRequestId)?.let {
            if (it.reason != reason) conflict("Этот запрос уже сохранён с другой причиной.")
            return OrderActionId(it.id)
        }
        if (task.status !in activeStatuses || task.status != request.expectedStatus ||
            attempt.acceptedVersionId != request.expectedTermsVersionId ||
            orders.latestSubmission(attemptId) != request.expectedSubmissionId
        ) conflict("Состояние заказа изменилось. Обновите страницу.")
        requireNoCancellation(attemptId)
        val id = orders.requestCancellation(attemptId, actorId, request.clientRequestId, reason)
        orders.record(taskId, attemptId, actorId, OrderEventKind.CANCELLATION_REQUESTED)
        return OrderActionId(id)
    }

    @Transactional
    fun decideCancellation(taskId: Long, cancellationId: Long, actorId: Long, action: CancellationAction) {
        val (task, attempt) = lockOrder(taskId, actorId)
        val attemptId = attempt.summary.id
        val request = orders.cancellation(attemptId, cancellationId) ?: unavailable()
        if ((action == CancellationAction.WITHDRAW) != (actorId == request.initiatorId)) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "Это действие доступно другой стороне.")
        }
        val (status, event) = when (action) {
            CancellationAction.ACCEPT -> CancellationStatus.ACCEPTED to OrderEventKind.CANCELLATION_ACCEPTED
            CancellationAction.REJECT -> CancellationStatus.REJECTED to OrderEventKind.CANCELLATION_REJECTED
            CancellationAction.WITHDRAW -> CancellationStatus.WITHDRAWN to OrderEventKind.CANCELLATION_WITHDRAWN
        }
        if (request.status == status && request.decidedBy == actorId) return
        if (task.status !in activeStatuses || request.status != CancellationStatus.PENDING) {
            conflict("Этот запрос уже закрыт. Обновите страницу.")
        }
        orders.decideCancellation(request.id, actorId, status)
        if (status == CancellationStatus.ACCEPTED) task.cancel()
        orders.record(taskId, attemptId, actorId, event)
    }

    private fun lockOrder(taskId: Long, actorId: Long, role: UserRole? = null): Pair<Task, AgreementAttempt> {
        val task = tasks.findLockedById(taskId) ?: unavailable()
        val attempt = agreements.findCurrent(taskId, actorId) ?: unavailable()
        if (role != null && role != attempt.roleOf(actorId)) {
            throw ResponseStatusException(HttpStatus.FORBIDDEN, "Это действие доступно другой стороне.")
        }
        return task to attempt
    }

    private fun requireNoCancellation(attemptId: Long) {
        if (orders.hasPendingCancellation(attemptId)) conflict("Сначала решите вопрос с запросом отмены.")
    }

    private fun requiredText(value: String?, max: Int, field: String): String {
        val text = value?.trim().orEmpty()
        if ('\u0000' in text || text.codePointCount(0, text.length) !in 1..max) {
            invalid("Введите поле «$field» от 1 до $max символов.")
        }
        return text
    }

    private fun unavailable(): Nothing = throw ResponseStatusException(HttpStatus.NOT_FOUND, "Заказ или действие недоступны.")
    private fun conflict(detail: String): Nothing = throw ResponseStatusException(HttpStatus.CONFLICT, detail)
    private fun invalid(detail: String): Nothing = throw ResponseStatusException(HttpStatus.BAD_REQUEST, detail)

    private companion object {
        val earlyStatuses = setOf(TaskStatus.DRAFT, TaskStatus.OPEN)
        val activeStatuses = setOf(TaskStatus.IN_PROGRESS, TaskStatus.REVIEW)
    }
}
