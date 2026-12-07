package com.freelanceplatform.backend.agreement

import com.freelanceplatform.backend.account.UserRole
import com.freelanceplatform.backend.application.ApplicationClosureReason
import com.freelanceplatform.backend.application.TaskApplicationRepository
import com.freelanceplatform.backend.order.OrderEventKind
import com.freelanceplatform.backend.order.OrderRepository
import com.freelanceplatform.backend.task.PricingType
import com.freelanceplatform.backend.task.Task
import com.freelanceplatform.backend.task.TaskRepository
import com.freelanceplatform.backend.task.TaskStatus
import java.math.BigDecimal
import java.time.temporal.ChronoUnit
import org.springframework.data.repository.findByIdOrNull
import org.springframework.http.HttpStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Isolation
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException

@Service
class AgreementService(
    private val tasks: TaskRepository,
    private val agreements: AgreementRepository,
    private val applications: TaskApplicationRepository,
    private val orders: OrderRepository,
) {
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    fun list(taskId: Long, actorId: Long): AgreementList {
        val attempts = agreements.list(taskId, actorId)
        if (attempts.isEmpty()) unavailable()
        return AgreementList(tasks.findByIdOrNull(taskId)?.title, attempts)
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    fun detail(taskId: Long, attemptId: Long, actorId: Long): AgreementDetails {
        val attempt = agreements.find(taskId, attemptId, actorId) ?: unavailable()
        val task = tasks.findByIdOrNull(taskId) ?: unavailable()
        val versions = agreements.versions(attempt)
        val accepted = versions.find { it.id == attempt.acceptedVersionId }
        val due = accepted?.terms?.durationDays?.let { attempt.startedAt?.plus(it.toLong(), ChronoUnit.DAYS) }
        return AgreementDetails(
            attempt = attempt.summary,
            taskStatus = task.status,
            myRole = attempt.roleOf(actorId),
            versions = versions,
            acceptedVersionId = attempt.acceptedVersionId,
            startedAt = attempt.startedAt,
            dueAt = due,
            archivedBy = attempt.archivedBy?.let(attempt::roleOf),
            archiveReason = attempt.archiveReason,
            cancellationPending = orders.hasPendingCancellation(attemptId),
        )
    }

    @Transactional
    fun propose(taskId: Long, attemptId: Long, actorId: Long, request: ProposeTermsRequest) {
        val (_, _, current) = active(taskId, attemptId, actorId, request.expectedVersionId)
        agreements.propose(attemptId, current.number + 1, actorId, request.toTerms())
        orders.record(taskId, attemptId, actorId, OrderEventKind.TERMS_PROPOSED)
    }

    @Transactional
    fun accept(taskId: Long, attemptId: Long, versionId: Long, actorId: Long) {
        val (task, attempt, current) = active(taskId, attemptId, actorId, versionId)
        if (attempt.acceptedVersionId == current.id) return
        if (current.terms.scope.isNullOrBlank() || current.terms.acceptanceCriteria.isNullOrBlank() ||
            (current.terms.durationDays ?: 0) !in 1..3650
        ) {
            conflict("Дополните объём работ, срок и критерии приёмки в новой версии условий.")
        }
        if (agreements.accept(versionId, actorId)) orders.record(taskId, attemptId, actorId, OrderEventKind.TERMS_CONFIRMED)
        val otherAcceptedAt = if (actorId == attempt.customerId) current.freelancerAcceptedAt else current.customerAcceptedAt
        if (otherAcceptedAt != null) {
            agreements.applyAcceptedVersion(attempt.summary.id, versionId)
            if (task.status == TaskStatus.AGREEMENT) {
                task.startWork()
                orders.record(taskId, attemptId, actorId, OrderEventKind.WORK_STARTED)
            } else {
                orders.record(taskId, attemptId, actorId, OrderEventKind.TERMS_APPLIED)
            }
        }
    }

    @Transactional
    fun revoke(taskId: Long, attemptId: Long, versionId: Long, actorId: Long) {
        val (task, _, _) = active(taskId, attemptId, actorId, versionId)
        if (task.status != TaskStatus.AGREEMENT) conflict("Подтверждение можно отозвать до начала работы.")
        if (agreements.revoke(versionId, actorId)) orders.record(taskId, attemptId, actorId, OrderEventKind.TERMS_REVOKED)
    }

    @Transactional
    fun refuse(taskId: Long, attemptId: Long, actorId: Long, request: RefuseAgreementRequest) {
        val (task, attempt, _) = active(taskId, attemptId, actorId, request.expectedVersionId)
        if (task.status != TaskStatus.AGREEMENT) conflict("Отказ доступен до начала работы.")
        val reason = text(request.reason, "причина отказа", 3000)
            ?: invalid("Укажите причину отказа.")
        val closure = if (attempt.roleOf(actorId) == UserRole.CUSTOMER) {
            ApplicationClosureReason.DECLINED
        } else {
            ApplicationClosureReason.WITHDRAWN
        }
        agreements.archive(attemptId, actorId, reason)
        applications.close(attempt.applicationId, closure)
        task.reopenAfterRefusal()
        orders.record(taskId, attemptId, actorId, OrderEventKind.AGREEMENT_REFUSED)
    }

    private fun active(taskId: Long, attemptId: Long, actorId: Long, expectedVersionId: Long): ActiveAgreement {
        val task = tasks.findLockedById(taskId) ?: unavailable()
        val attempt = agreements.find(taskId, attemptId, actorId) ?: unavailable()
        if (attempt.summary.archivedAt != null || task.selectedApplicationId != attempt.applicationId) {
            conflict("Это согласование уже закрыто.")
        }
        if (task.status != TaskStatus.AGREEMENT && task.status != TaskStatus.IN_PROGRESS) {
            conflict("В текущем статусе изменить условия нельзя.")
        }
        if (orders.hasPendingCancellation(attemptId)) conflict("Сначала решите вопрос с запросом отмены.")
        val current = agreements.versions(attempt, latestOnly = true).single()
        if (expectedVersionId != current.id) conflict("Появилась новая версия условий. Проверьте её перед действием.")
        return ActiveAgreement(task, attempt, current)
    }

    private fun ProposeTermsRequest.toTerms(): TermsContent {
        val estimate = estimatedHours?.let { positive(it, "оценка часов") }
        val limit = hourLimit?.let { positive(it, "лимит часов") }
        if (pricingType == PricingType.FIXED && (estimate != null || limit != null)) {
            invalid("Оценку и лимит часов можно указать для почасовой ставки.")
        }
        return TermsContent(
            scope = text(scope, "объём работ", 20_000) ?: invalid("Заполните объём работ."),
            exclusions = text(exclusions, "исключения"),
            pricingType = pricingType,
            price = positive(price, "цена или ставка"),
            estimatedHours = estimate,
            hourLimit = limit,
            durationDays = positive(durationDays, "срок", 3650),
            acceptanceCriteria = text(acceptanceCriteria, "критерии приёмки") ?: invalid("Заполните критерии приёмки."),
            materials = text(materials, "материалы и зависимости"),
            additionalExpenses = text(additionalExpenses, "дополнительные расходы"),
            revisionPolicy = text(revisionPolicy, "порядок исправлений"),
        )
    }

    private fun text(input: String?, field: String, max: Int = 5000): String? {
        val value = input?.trim()?.takeUnless(String::isEmpty) ?: return null
        if ('\u0000' in value || value.codePointCount(0, value.length) > max) {
            invalid("Проверьте поле «$field». Допустимо до $max символов.")
        }
        return value
    }

    private fun positive(value: BigDecimal, field: String, max: Int = Int.MAX_VALUE): Int {
        val number = try { value.intValueExact() } catch (_: ArithmeticException) {
            invalid("Укажите целое число в поле «$field».")
        }
        if (number !in 1..max) invalid("Укажите в поле «$field» число от 1 до $max.")
        return number
    }

    private fun unavailable(): Nothing = throw ResponseStatusException(HttpStatus.NOT_FOUND, "Условия недоступны.")
    private fun conflict(detail: String): Nothing = throw ResponseStatusException(HttpStatus.CONFLICT, detail)
    private fun invalid(detail: String): Nothing = throw ResponseStatusException(HttpStatus.BAD_REQUEST, detail)

    private data class ActiveAgreement(val task: Task, val attempt: AgreementAttempt, val current: TermsVersion)
}
