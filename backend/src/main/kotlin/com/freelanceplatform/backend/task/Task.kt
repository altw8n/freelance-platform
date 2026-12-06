package com.freelanceplatform.backend.task

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table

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

    @field:Column(name = "selected_application_id")
    var selectedApplicationId: Long? = null
        protected set

    internal fun selectApplication(applicationId: Long) {
        selectedApplicationId = applicationId
    }

    internal fun updateBudget(budget: TaskBudget) {
        budgetType = budget.type
        budgetAmount = budget.amount
    }

    internal fun publish() {
        if (status != TaskStatus.DRAFT) {
            throw TaskPublicationException("Only drafts can be published")
        }
        if (title.isNullOrBlank() || description.isNullOrBlank()) {
            throw TaskPublicationException("A title and description are required")
        }
        if (budgetType == TaskBudgetType.UNSPECIFIED) {
            throw TaskPublicationException("A task budget is required")
        }
        status = TaskStatus.PUBLISHED
    }
}
