package com.freelanceplatform.backend.application

import com.freelanceplatform.backend.PostgresTestConfiguration
import com.freelanceplatform.backend.account.User
import com.freelanceplatform.backend.account.UserRepository
import com.freelanceplatform.backend.account.UserRole
import com.freelanceplatform.backend.agreement.AgreementService
import com.freelanceplatform.backend.agreement.ProposeTermsRequest
import com.freelanceplatform.backend.order.CancellationAction
import com.freelanceplatform.backend.order.OrderEventKind
import com.freelanceplatform.backend.order.OrderService
import com.freelanceplatform.backend.order.RequestCancellation
import com.freelanceplatform.backend.order.ReviewDecision
import com.freelanceplatform.backend.order.ReviewResultRequest
import com.freelanceplatform.backend.order.SubmitResultRequest
import com.freelanceplatform.backend.report.CreateReportRequest
import com.freelanceplatform.backend.report.HideReviewRequest
import com.freelanceplatform.backend.report.ModerationKind
import com.freelanceplatform.backend.report.ReportCategory
import com.freelanceplatform.backend.report.ReportService
import com.freelanceplatform.backend.report.ReportStatus
import com.freelanceplatform.backend.report.ReportTargetType
import com.freelanceplatform.backend.report.UpdateReportRequest
import com.freelanceplatform.backend.review.CreateReviewRequest
import com.freelanceplatform.backend.review.ReviewService
import com.freelanceplatform.backend.task.PricingType
import com.freelanceplatform.backend.task.TaskBudget
import com.freelanceplatform.backend.task.TaskBudgetType
import com.freelanceplatform.backend.task.TaskService
import com.freelanceplatform.backend.task.TaskStatus
import jakarta.persistence.EntityManager
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.context.annotation.Import
import org.springframework.http.HttpStatus
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.server.ResponseStatusException

@SpringBootTest
@Import(PostgresTestConfiguration::class)
@Transactional
class TaskApplicationIntegrationTest @Autowired constructor(
    private val users: UserRepository,
    private val tasks: TaskService,
    private val applications: TaskApplicationService,
    private val agreements: AgreementService,
    private val orders: OrderService,
    private val reviews: ReviewService,
    private val reports: ReportService,
    private val database: JdbcTemplate,
    private val entityManager: EntityManager,
) {
    @Test
    fun `withdrawing keeps the offer in history but removes it from selection and feed counts`() {
        val owner = user(UserRole.CUSTOMER)
        val freelancer = freelancer()
        val candidate = freelancer()
        val task = tasks.createDraft(
            owner, "Бот для записи клиентов", "Нужен бот, который записывает клиентов и напоминает им о встрече.",
            TaskBudget(TaskBudgetType.OPEN_TO_OFFERS, pricingType = PricingType.HOURLY),
        )
        val taskId = checkNotNull(task.id)
        tasks.publishTask(taskId, owner)
        val proposal = CreateTaskApplicationRequest(
            price = 1200.toBigDecimal(),
            terms = "Реализую сценарий записи, форму и проверку ограничений с тестами.",
            pricingType = PricingType.HOURLY,
        )
        applications.create(taskId, freelancer, proposal)
        applications.create(taskId, candidate, proposal)
        val first = applications.listMine(freelancer, selectedOnly = false).single()
        val second = applications.listMine(candidate, selectedOnly = false).single()
        assertNull(first.durationDays)
        assertEquals(TaskApplicationState.SENT, first.state)
        assertEquals(HttpStatus.NOT_FOUND, assertFailsWith<ResponseStatusException> {
            applications.withdraw(taskId, second.id, freelancer)
        }.statusCode)

        applications.withdraw(taskId, first.id, freelancer)
        assertEquals(TaskApplicationState.WITHDRAWN, applications.listMine(freelancer, selectedOnly = false).single().state)
        assertEquals(1L, tasks.describeTasks(listOf(task)).single().applicationCount)
        assertFalse(tasks.canEdit(task))
        assertEquals(HttpStatus.CONFLICT, assertFailsWith<ResponseStatusException> {
            applications.create(taskId, freelancer, proposal)
        }.statusCode)
        assertEquals(HttpStatus.CONFLICT, assertFailsWith<ResponseStatusException> {
            applications.select(taskId, first.id, owner)
        }.statusCode)

        applications.select(taskId, second.id, owner)
        entityManager.flush()
        val order = applications.listMine(candidate, selectedOnly = true).single()
        assertEquals(TaskStatus.AGREEMENT, order.taskStatus)
        assertEquals(TaskApplicationState.SELECTED, order.state)
        assertFalse(order.canWithdraw)
        assertEquals(emptyList(), applications.listMine(freelancer, selectedOnly = true))
    }

    @Test
    fun `only two confirmations of the same version start work and later amendments preserve the start`() {
        val owner = user(UserRole.CUSTOMER)
        val freelancer = freelancer()
        val taskId = checkNotNull(tasks.createDraft(
            owner, "Бот для записи клиентов", "Нужен бот, который записывает клиентов и напоминает им о встрече.",
            TaskBudget(TaskBudgetType.OPEN_TO_OFFERS),
        ).id)
        tasks.publishTask(taskId, owner)
        applications.create(taskId, freelancer, CreateTaskApplicationRequest(
            price = 1200.toBigDecimal(),
            terms = "Реализую сценарий записи, форму и проверку ограничений с тестами.",
            pricingType = PricingType.HOURLY,
        ))
        applications.select(taskId, applications.listMine(freelancer, selectedOnly = false).single().id, owner)
        val attempt = agreements.list(taskId, owner).attempts.single().id
        val initial = agreements.detail(taskId, attempt, owner).versions.first()
        assertNull(initial.terms.acceptanceCriteria)
        assertNull(initial.customerAcceptedAt)
        val proposal = ProposeTermsRequest(
            expectedVersionId = initial.id,
            scope = "Бот сохраняет заявки и отправляет подтверждение.",
            pricingType = PricingType.HOURLY,
            price = 1200.toBigDecimal(),
            durationDays = 7.toBigDecimal(),
            acceptanceCriteria = "После выбора слота клиент получает сообщение с датой.",
        )
        agreements.propose(taskId, attempt, owner, proposal)
        val second = agreements.detail(taskId, attempt, owner).versions.first()
        agreements.accept(taskId, attempt, second.id, owner)
        agreements.propose(taskId, attempt, freelancer, proposal.copy(expectedVersionId = second.id))
        val third = agreements.detail(taskId, attempt, owner).versions.first()
        agreements.accept(taskId, attempt, third.id, freelancer)
        assertNull(agreements.detail(taskId, attempt, owner).startedAt)
        assertEquals(HttpStatus.CONFLICT, assertFailsWith<ResponseStatusException> {
            agreements.accept(taskId, attempt, second.id, freelancer)
        }.statusCode)
        agreements.accept(taskId, attempt, third.id, owner)
        val started = agreements.detail(taskId, attempt, owner)
        assertEquals(TaskStatus.IN_PROGRESS, started.taskStatus)
        assertEquals(third.id, started.acceptedVersionId)

        agreements.propose(taskId, attempt, owner, proposal.copy(
            expectedVersionId = third.id, durationDays = 12.toBigDecimal(),
        ))
        val pending = agreements.detail(taskId, attempt, owner)
        assertEquals(started.dueAt, pending.dueAt)
        val amendment = pending.versions.first()
        agreements.accept(taskId, attempt, amendment.id, owner)
        agreements.accept(taskId, attempt, amendment.id, freelancer)
        val changed = agreements.detail(taskId, attempt, owner)
        assertEquals(started.startedAt, changed.startedAt)
        assertEquals(started.dueAt?.plusSeconds(5 * 86_400), changed.dueAt)
        assertEquals(amendment.id, changed.acceptedVersionId)
    }

    @Test
    fun `pending cancellation blocks review and rejecting it allows an idempotent acceptance`() {
        val owner = user(UserRole.CUSTOMER)
        val freelancer = freelancer()
        val taskId = checkNotNull(tasks.createDraft(
            owner, "Бот для бронирования", "Нужен бот для бронирования, который покажет клиенту доступные даты.",
            TaskBudget(TaskBudgetType.OPEN_TO_OFFERS),
        ).id)
        tasks.publishTask(taskId, owner)
        applications.create(taskId, freelancer, CreateTaskApplicationRequest(
            price = 1200.toBigDecimal(),
            terms = "Реализую сценарий записи, форму и проверку ограничений с тестами.",
            pricingType = PricingType.FIXED,
        ))
        applications.select(taskId, applications.listMine(freelancer, selectedOnly = false).single().id, owner)
        val attempt = agreements.list(taskId, owner).attempts.single().id
        val initial = agreements.detail(taskId, attempt, owner).versions.first().id
        agreements.propose(taskId, attempt, owner, ProposeTermsRequest(
            expectedVersionId = initial,
            scope = "Бот сохраняет заявки и отправляет подтверждение.",
            pricingType = PricingType.FIXED,
            price = 1200.toBigDecimal(),
            durationDays = 7.toBigDecimal(),
            acceptanceCriteria = "После выбора слота клиент получает сообщение с датой.",
        ))
        val accepted = agreements.detail(taskId, attempt, owner).versions.first().id
        agreements.accept(taskId, attempt, accepted, owner)
        agreements.accept(taskId, attempt, accepted, freelancer)
        val payload = SubmitResultRequest(UUID.randomUUID(), accepted, "Бот готов. В описании приложена инструкция.")
        val result = orders.submit(taskId, freelancer, payload)
        assertEquals(result, orders.submit(taskId, freelancer, payload))

        val cancel = orders.requestCancellation(taskId, owner, RequestCancellation(
            UUID.randomUUID(), TaskStatus.REVIEW, accepted, result.id, "Нужно обсудить отмену.",
        ))
        val decision = ReviewResultRequest(ReviewDecision.ACCEPTED)
        assertEquals(HttpStatus.CONFLICT, assertFailsWith<ResponseStatusException> {
            orders.review(taskId, result.id, owner, decision)
        }.statusCode)
        assertEquals(TaskStatus.REVIEW, orders.workflow(taskId, freelancer).taskStatus)
        orders.decideCancellation(taskId, cancel.id, freelancer, CancellationAction.REJECT)
        orders.review(taskId, result.id, owner, decision)
        orders.review(taskId, result.id, owner, decision)
        val workflow = orders.workflow(taskId, freelancer)
        assertEquals(TaskStatus.COMPLETED, workflow.taskStatus)
        assertEquals(accepted, workflow.submissions.single().termsVersionId)
        assertEquals(1, workflow.history.count { it.kind == OrderEventKind.RESULT_ACCEPTED })

        val reviewInput = CreateReviewRequest(5.toBigDecimal(), "Работа принята по согласованным критериям.")
        val review = reviews.create(taskId, owner, reviewInput)
        assertEquals(review, reviews.create(taskId, owner, reviewInput))
        assertEquals(1L, reviews.profile(freelancer, null, 20).count)
        val report = reports.create(freelancer, CreateReportRequest(
            ReportTargetType.REVIEW, review.review.id, ReportCategory.OTHER, "Прошу проверить отзыв.",
        ))
        assertEquals(emptyList(), reports.mine(owner, null).items)
        assertEquals(HttpStatus.FORBIDDEN, assertFailsWith<ResponseStatusException> {
            reports.detail(owner, report.id)
        }.statusCode)
        val operator = user(UserRole.CUSTOMER)
        database.update("INSERT INTO report_operators (user_id) VALUES (?)", operator)
        reports.hideReview(operator, report.id, HideReviewRequest("Нарушение правил публикации."))
        reports.update(operator, report.id, UpdateReportRequest(
            0, ReportStatus.CLOSED, "Отзыв скрыт.", "Закрытая заметка.",
        ))
        val rating = reviews.profile(freelancer, null, 20)
        assertEquals(0L, rating.count)
        assertNull(rating.average)
        assertEquals(false, orders.workflow(taskId, freelancer).review?.visible)
        val closed = reports.mine(freelancer, null).items.single()
        assertEquals("Отзыв скрыт.", closed.response)
        val audit = reports.detail(operator, report.id)
        assertEquals("Закрытая заметка.", audit.operatorNotes)
        assertEquals(listOf(ModerationKind.REPORT_UPDATED, ModerationKind.REVIEW_HIDDEN), audit.actions.map { it.kind })

        reports.update(operator, report.id, UpdateReportRequest(1, ReportStatus.IN_REVIEW))
        val reopened = reports.detail(operator, report.id)
        assertEquals(2, reopened.revision)
        assertEquals(ReportStatus.IN_REVIEW, reopened.report.status)
        assertNull(reopened.report.response)
        assertNull(reopened.operatorNotes)
    }

    private fun user(role: UserRole): Long =
        checkNotNull(users.saveAndFlush(User("${UUID.randomUUID()}@example.test", "test-hash", role)).id)

    private fun freelancer(): Long {
        val id = user(UserRole.FREELANCER)
        database.update("INSERT INTO freelancer_profiles (user_id, first_name, last_name) VALUES (?, 'Анна', 'Петрова')", id)
        database.update("INSERT INTO freelancer_skills (user_id, position, skill) VALUES (?, 0, 'Kotlin')", id)
        database.update(
            """
            INSERT INTO portfolio_projects (owner_id, title, type, description, contribution, created_at, updated_at)
            VALUES (?, 'Проект', 'STUDY', 'Учебный проект', 'Разработка', now(), now())
            """.trimIndent(),
            id,
        )
        return id
    }
}
