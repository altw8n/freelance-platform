package com.freelanceplatform.backend.task

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant

@Entity
@Table(name = "tasks")
class Task(
    @field:Column(name = "customer_id", nullable = false)
    var customerId: Long,

    var title: String?,

    @field:Column(columnDefinition = "TEXT")
    var description: String?
) {
    @field:Id
    @field:GeneratedValue(strategy = GenerationType.IDENTITY)
    var id: Long? = null
        protected set


    @field:Enumerated(EnumType.STRING)
    @field:Column(nullable = false, length = 32)
    var status: TaskStatus = TaskStatus.DRAFT
        protected set

    @field:Enumerated(EnumType.STRING)
    @field:Column(name = "budget_type", nullable = false, length = 32)
    var budgetType: TaskBudgetType = TaskBudgetType.UNSPECIFIED
        protected set

    @field:Column(name = "budget_amount")
    var budgetAmount: Int? = null
        protected set

    @field:Enumerated(EnumType.STRING)
    @field:Column(name = "pricing_type", nullable = false, length = 16)
    var pricingType: PricingType = PricingType.FIXED
        protected set

    @field:Column(name = "hourly_min")
    var hourlyMin: Int? = null
        protected set

    @field:Column(name = "hourly_max")
    var hourlyMax: Int? = null
        protected set

    @field:Enumerated(EnumType.STRING)
    @field:Column(length = 20)
    var category: TaskCategory? = null
        protected set

    @field:Enumerated(EnumType.STRING)
    @field:Column(name = "experience_level", length = 16)
    var experienceLevel: ExperienceLevel? = null
        protected set

    @field:Column(name = "estimated_days")
    var estimatedDays: Int? = null
        protected set

    @field:Column(name = "published_at")
    var publishedAt: Instant? = null
        protected set

    @field:Column(name = "publication_version", nullable = false)
    var publicationVersion: Int = 0
        protected set

    @field:Column(name = "selected_application_id")
    var selectedApplicationId: Long? = null
        protected set

    internal fun selectApplication(applicationId: Long) {
        check(status == TaskStatus.OPEN) { "Only open tasks can move to agreement" }
        selectedApplicationId = applicationId
        status = TaskStatus.AGREEMENT
    }

    internal fun startWork() {
        check(status == TaskStatus.AGREEMENT && selectedApplicationId != null)
        status = TaskStatus.IN_PROGRESS
    }

    internal fun reopenAfterRefusal() {
        check(status == TaskStatus.AGREEMENT && selectedApplicationId != null)
        selectedApplicationId = null
        status = TaskStatus.OPEN
    }

    internal fun submitForReview() {
        check(status == TaskStatus.IN_PROGRESS)
        status = TaskStatus.REVIEW
    }

    internal fun resolveReview(accepted: Boolean) {
        check(status == TaskStatus.REVIEW)
        status = if (accepted) TaskStatus.COMPLETED else TaskStatus.IN_PROGRESS
    }

    internal fun cancel() {
        check(status in setOf(TaskStatus.DRAFT, TaskStatus.OPEN, TaskStatus.IN_PROGRESS, TaskStatus.REVIEW))
        status = TaskStatus.CANCELLED
    }

    internal fun updateBudget(budget: TaskBudget) {
        budgetType = budget.type
        budgetAmount = budget.amount
        pricingType = budget.pricingType
        hourlyMin = budget.hourlyMin
        hourlyMax = budget.hourlyMax
    }

    internal fun updateOptions(options: TaskOptionsRequest) {
        estimatedDays = options.days()
        category = options.category
        experienceLevel = options.experienceLevel
    }

    internal fun publish() {
        if (status != TaskStatus.DRAFT) {
            throw TaskPublicationException("Only drafts can be published")
        }
        validatePublication()
        status = TaskStatus.OPEN
        publishedAt = Instant.now()
        publicationVersion = 1
    }

    internal fun recordPublicationEdit() {
        validatePublication()
        publicationVersion += 1
    }

    private fun validatePublication() {
        if ((title?.length ?: 0) !in 8..120) {
            throw TaskPublicationException("Укажите название от 8 до 120 символов.")
        }
        if ((description?.length ?: 0) !in 40..20_000) {
            throw TaskPublicationException("Добавьте описание от 40 до 20 000 символов.")
        }
        if (budgetType == TaskBudgetType.UNSPECIFIED) {
            throw TaskPublicationException("Укажите бюджет, диапазон ставки или выберите «Обсуждается».")
        }
    }
}
