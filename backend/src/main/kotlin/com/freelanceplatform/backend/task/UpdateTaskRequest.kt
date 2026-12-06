package com.freelanceplatform.backend.task

data class UpdateTaskRequest(
    val title: String? = null,
    val description: String? = null,
)
