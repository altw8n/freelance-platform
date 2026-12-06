package com.freelanceplatform.backend.task

data class TaskResponse(
    val id: Long,
    val title: String?,
    val description: String?,
    val status: TaskStatus,
    val budget: TaskBudget,
)
