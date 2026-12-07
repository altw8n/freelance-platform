package com.freelanceplatform.backend.message

import java.time.Instant
import java.util.UUID

data class ConversationResponse(
    val id: Long,
    val taskId: Long,
    val taskTitle: String?,
    val otherName: String,
    val otherUserId: Long,
    val lastActivityAt: Instant,
    val lastMessage: String?,
)

data class MessageResponse(
    val id: Long,
    val own: Boolean,
    val body: String,
    val createdAt: Instant,
)

data class MessagePage(val messages: List<MessageResponse>, val hasMore: Boolean)
data class SendMessageRequest(val clientMessageId: UUID, val body: String)
data class ConversationLink(val id: Long)
