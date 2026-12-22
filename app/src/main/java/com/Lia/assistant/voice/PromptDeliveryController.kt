package com.Lia.assistant.voice

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

data class PendingChatPrompt(
    val title: String,
    val promptText: String,
    val conversationId: String = UUID.randomUUID().toString()
)

object PromptDeliveryController {
    private val _pending = MutableStateFlow<PendingChatPrompt?>(null)
    val pending: StateFlow<PendingChatPrompt?> = _pending.asStateFlow()

    fun deliver(title: String, promptText: String): PendingChatPrompt? {
        val cleanPrompt = promptText.trim()
        if (cleanPrompt.isEmpty()) return null
        val cleanTitle = title.trim().ifBlank { "Generated Prompt" }
        val payload = PendingChatPrompt(
            title = cleanTitle,
            promptText = cleanPrompt
        )
        _pending.value = payload
        return payload
    }

    fun consume() {
        _pending.value = null
    }
}
