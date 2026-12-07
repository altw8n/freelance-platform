package com.freelanceplatform.backend.task

data class CreateTaskRequest(
    val title: String? = null,
    val description: String? = null,
    val budget: TaskBudgetRequest? = null,
    val options: TaskOptionsRequest? = null,
)
