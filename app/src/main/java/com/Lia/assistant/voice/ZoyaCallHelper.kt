package com.Lia.assistant.voice

import org.json.JSONObject

/**
 * Formats incoming call announcement templates and standard Zoya structured action blocks.
 */
object ZoyaCallHelper {
    const val DEFAULT_TEMPLATE = "जितेंद्र, {caller_name} का फ़ोन आ रहा है।"

    fun formatAnnouncement(
        template: String?,
        callerDisplayName: String?,
        phoneE164: String?
    ): String {
        val cleanName = callerDisplayName?.trim().orEmpty()
        val cleanPhone = phoneE164?.trim().orEmpty()
        val label = when {
            cleanName.isNotEmpty() -> cleanName
            cleanPhone.filter { it.isDigit() }.length >= 4 ->
                "अनजान नंबर (आखिरी 4 अंक ${cleanPhone.filter { it.isDigit() }.takeLast(4)})"
            else -> "अनजान नंबर"
        }
        val tpl = template?.trim().orEmpty().ifBlank { DEFAULT_TEMPLATE }
        return if (tpl.contains("{caller_name}")) {
            tpl.replace("{caller_name}", label)
        } else {
            "$tpl ($label)"
        }
    }

    fun buildActionBlock(
        app: String,
        intent: String,
        target: String,
        authRequired: Boolean,
        fallbackIfOffline: String
    ): JSONObject = JSONObject()
        .put("app", app)
        .put("intent", intent)
        .put("target", target)
        .put("auth_required", authRequired)
        .put("fallback_if_offline", fallbackIfOffline)
}
