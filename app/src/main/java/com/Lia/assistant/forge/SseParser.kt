package com.Lia.assistant.forge

import org.json.JSONObject

object SseParser {
    fun extractDataPayload(line: String): String? {
        val trimmed = line.trim()
        if (!trimmed.startsWith("data:")) return null
        val payload = trimmed.removePrefix("data:").trim()
        if (payload.isEmpty() || payload == "[DONE]") return null
        return payload
    }

    fun extractText(dataJson: String): String {
        val root = runCatching { JSONObject(dataJson) }.getOrNull() ?: return ""
        val candidates = root.optJSONArray("candidates") ?: return ""
        val first = candidates.optJSONObject(0) ?: return ""
        val parts = first.optJSONObject("content")?.optJSONArray("parts") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val part = parts.optJSONObject(i) ?: continue
            if (part.optBoolean("thought", false)) continue
            val t = part.optString("text")
            if (t.isNotEmpty()) sb.append(t)
        }
        return sb.toString()
    }

    fun extractFinishReason(dataJson: String): String? {
        val root = runCatching { JSONObject(dataJson) }.getOrNull() ?: return null
        val candidates = root.optJSONArray("candidates") ?: return null
        val first = candidates.optJSONObject(0) ?: return null
        return first.optString("finishReason").takeIf { it.isNotBlank() }
    }

    fun extractError(dataJson: String): String? {
        val root = runCatching { JSONObject(dataJson) }.getOrNull() ?: return null
        val err = root.optJSONObject("error") ?: return null
        val msg = err.optString("message").ifBlank { err.optString("status") }
        return msg.takeIf { it.isNotBlank() }
    }
}
