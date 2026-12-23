package com.Lia.assistant.voice

import android.content.Context
import com.Lia.assistant.data.NovaPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class QueuedWhatsAppMessage(
    val id: String,
    val recipientName: String,
    val phoneE164: String,
    val messageText: String,
    val language: String,
    val createdAtMs: Long
)

/**
 * Durable local queue for outgoing WhatsApp messages when offline and queue_if_offline = true.
 */
object OfflineMessageQueue {
    private const val KEY_QUEUE = "zoya_offline_whatsapp_queue"
    private const val MAX_ITEMS = 25

    fun parseList(rawJson: String): List<QueuedWhatsAppMessage> {
        if (rawJson.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(rawJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val msg = o.optString("message_text").trim()
                    if (msg.isEmpty()) continue
                    add(
                        QueuedWhatsAppMessage(
                            id = o.optString("id").ifBlank { "q_$i" },
                            recipientName = o.optString("recipient_name"),
                            phoneE164 = o.optString("phone_e164"),
                            messageText = msg,
                            language = o.optString("language", "hinglish"),
                            createdAtMs = o.optLong("created_at_ms", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun serialize(items: List<QueuedWhatsAppMessage>): String {
        val arr = JSONArray()
        items.takeLast(MAX_ITEMS).forEach { m ->
            arr.put(
                JSONObject()
                    .put("id", m.id)
                    .put("recipient_name", m.recipientName)
                    .put("phone_e164", m.phoneE164)
                    .put("message_text", m.messageText)
                    .put("language", m.language)
                    .put("created_at_ms", m.createdAtMs)
            )
        }
        return arr.toString()
    }

    fun enqueue(
        context: Context,
        recipientName: String,
        phoneE164: String,
        messageText: String,
        language: String,
        nowMs: Long = System.currentTimeMillis()
    ): QueuedWhatsAppMessage {
        val existing = list(context).toMutableList()
        val item = QueuedWhatsAppMessage(
            id = UUID.randomUUID().toString().take(8),
            recipientName = recipientName.trim(),
            phoneE164 = phoneE164.trim(),
            messageText = messageText.trim(),
            language = language.ifBlank { "hinglish" },
            createdAtMs = nowMs
        )
        existing.add(item)
        NovaPreferences.putString(context, KEY_QUEUE, serialize(existing))
        return item
    }

    fun list(context: Context): List<QueuedWhatsAppMessage> =
        parseList(NovaPreferences.getString(context, KEY_QUEUE, ""))

    fun remove(context: Context, id: String) {
        val filtered = list(context).filterNot { it.id == id }
        NovaPreferences.putString(context, KEY_QUEUE, serialize(filtered))
    }

    fun pendingCount(context: Context): Int = list(context).size
}
