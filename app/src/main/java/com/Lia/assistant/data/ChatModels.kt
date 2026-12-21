package com.Lia.assistant.data

import java.util.UUID

data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val isUser: Boolean,
    val isStreaming: Boolean = false,
    val isError: Boolean = false,
    val isForgeLaunch: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

data class ConversationRecord(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val preview: String,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val mode: String = "CHAT",
    val messages: List<ChatMessage> = emptyList()
)
