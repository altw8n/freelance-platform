package com.freelanceplatform.backend.task

import com.freelanceplatform.backend.application.TaskApplicationState
import java.time.Instant

data class TaskResponse(
    val id: Long,
    val title: String?,
    val description: String?,
    val status: TaskStatus,
    val budget: TaskBudget,
    val category: TaskCategory?,
    val experienceLevel: ExperienceLevel?,
    val estimatedDays: Int?,
    val publishedAt: Instant?,
    val publicationVersion: Int,
    val applicationCount: Long,
)

data class TaskDetailsResponse(
    val task: TaskResponse,
    val isOwner: Boolean,
    val applicationState: TaskApplicationState?,
    val canEdit: Boolean,
    val conversationId: Long?,
    val hasAgreement: Boolean,
)

internal fun Task.toResponse(applicationCount: Long = 0): TaskResponse =
    TaskResponse(
        id = checkNotNull(id),
        title = title,
        description = description,
        status = status,
        budget = TaskBudget(budgetType, budgetAmount, pricingType, hourlyMin, hourlyMax),
        category = category,
        experienceLevel = experienceLevel,
        estimatedDays = estimatedDays,
        publishedAt = publishedAt,
        publicationVersion = publicationVersion,
        applicationCount = applicationCount,
    )
