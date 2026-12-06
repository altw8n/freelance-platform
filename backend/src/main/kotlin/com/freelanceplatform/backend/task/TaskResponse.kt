package com.freelanceplatform.backend.task

import com.freelanceplatform.backend.application.TaskApplicationState

data class TaskResponse(
    val id: Long,
    val title: String?,
    val description: String?,
    val status: TaskStatus,
    val budget: TaskBudget,
)

data class TaskDetailsResponse(
    val task: TaskResponse,
    val isOwner: Boolean,
    val applicationState: TaskApplicationState?,
)
