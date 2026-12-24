package com.Lia.assistant.core

import android.content.ClipboardManager
import android.content.Context

enum class ClipboardAction(val label: String) {
    SUMMARIZE("Summarize"),
    TRANSLATE("Translate HI/EN"),
    EXPLAIN("Explain"),
    FIX_GRAMMAR("Polish")
}

object ClipboardIntelHelper {
    fun readCurrentText(context: Context): String {
        val cm = context.applicationContext.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return ""
        val clip = runCatching { cm.primaryClip }.getOrNull() ?: return ""
        if (clip.itemCount <= 0) return ""
        return clip.getItemAt(0).coerceToText(context)?.toString()?.trim().orEmpty()
    }

    fun buildPrompt(action: ClipboardAction, text: String): String {
        val snippet = text.trim().take(2400)
        return when (action) {
            ClipboardAction.SUMMARIZE ->
                "Summarize this copied text in 3 crisp bullet points:\n\n$snippet"
            ClipboardAction.TRANSLATE ->
                "Translate this text naturally (Hindi/Hinglish if English, or English if Hindi):\n\n$snippet"
            ClipboardAction.EXPLAIN ->
                "Explain this text simply with one practical takeaway:\n\n$snippet"
            ClipboardAction.FIX_GRAMMAR ->
                "Fix grammar and polish this text while keeping the original meaning:\n\n$snippet"
        }
    }
}
