package com.Lia.assistant.agent.whatsapp

import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.Lia.assistant.action.CommIntents
import com.Lia.assistant.action.ContactResolver
import com.Lia.assistant.action.NovaAccessibilityService
import org.json.JSONArray
import org.json.JSONObject

data class UnreadMessageEntry(val sender: String, val text: String, val postedAtMs: Long)

class LiaNotificationListenerService : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val pkg = sbn?.packageName ?: return
        if (pkg != "com.whatsapp" && pkg != "com.whatsapp.w4b") return
        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence("android.title")?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence("android.text")?.toString()?.trim().orEmpty()
        if (title.isNotEmpty() && text.isNotEmpty()) {
            WhatsAppUnreadStore.add(UnreadMessageEntry(title, text, sbn.postTime))
        }
    }
}

object WhatsAppUnreadStore {
    private val entries = ArrayDeque<UnreadMessageEntry>()

    @Synchronized
    fun add(entry: UnreadMessageEntry) {
        entries.addFirst(entry)
        while (entries.size > 25) entries.removeLast()
    }

    @Synchronized
    fun list(): List<UnreadMessageEntry> = entries.toList()

    @Synchronized
    fun clear() = entries.clear()
}

enum class WhatsAppAction {
    READ_UNREAD,
    SEND_MESSAGE,
    READ_CHAT,
    SEARCH_CHAT,
    MUTE_CHAT,
    UNMUTE_CHAT,
    MARK_READ
}

object WhatsAppAgent {
    private var lastPendingTarget: String? = null
    private var lastPendingMessage: String? = null

    fun execute(context: Context, args: JSONObject): JSONObject {
        val action = runCatching {
            WhatsAppAction.valueOf(args.optString("action").trim().uppercase())
        }.getOrElse { return JSONObject().put("error", "invalid_whatsapp_action") }

        val target = args.optString("target").trim()
        val message = args.optString("message")

        return when (action) {
            WhatsAppAction.READ_UNREAD -> {
                val arr = JSONArray()
                WhatsAppUnreadStore.list().forEach { e ->
                    arr.put(JSONObject().put("sender", e.sender).put("text", e.text))
                }
                JSONObject().put("result", "ok").put("unread", arr)
            }

            WhatsAppAction.SEND_MESSAGE -> {
                val matches = ContactResolver.lookupAll(context, target)
                if (matches.size > 1 && !matches.first().name.equals(target, ignoreCase = true)) {
                    return JSONObject()
                        .put("result", "contact_ambiguous")
                        .put("matches", JSONArray(matches.map { it.name }))
                }
                val best = matches.firstOrNull()
                    ?: return JSONObject().put("result", "contact_not_found")
                val opened = CommIntents.openWhatsAppComposer(context, best.number, message)
                if (!opened) return JSONObject().put("result", "whatsapp_unavailable")
                lastPendingTarget = best.name
                lastPendingMessage = message
                JSONObject()
                    .put("result", "waiting_for_confirmation")
                    .put("contact", best.name)
                    .put("note", "Ask user for confirmation before sending.")
            }

            WhatsAppAction.READ_CHAT -> {
                val svc = NovaAccessibilityService.instance
                    ?: return JSONObject().put("result", "accessibility_not_enabled")
                JSONObject().put("result", "ok").put("messages", JSONArray(svc.readScreen(30, 60)))
            }

            WhatsAppAction.SEARCH_CHAT -> {
                val svc = NovaAccessibilityService.instance
                    ?: return JSONObject().put("result", "accessibility_not_enabled")
                svc.tapText("Search")
                JSONObject().put("result", if (svc.typeText(target)) "searched" else "search_unavailable")
            }

            WhatsAppAction.MUTE_CHAT,
            WhatsAppAction.UNMUTE_CHAT,
            WhatsAppAction.MARK_READ -> {
                val svc = NovaAccessibilityService.instance
                    ?: return JSONObject().put("result", "accessibility_not_enabled")
                val label = when (action) {
                    WhatsAppAction.MUTE_CHAT -> "Mute"
                    WhatsAppAction.UNMUTE_CHAT -> "Unmute"
                    else -> "Mark as read"
                }
                JSONObject().put("result", if (svc.tapText(label)) "done" else "element_not_found")
            }
        }
    }

    fun control(args: JSONObject): JSONObject {
        val cmd = args.optString("command").trim().uppercase()
        return when (cmd) {
            "CONFIRM" -> {
                val svc = NovaAccessibilityService.instance
                    ?: return JSONObject().put("result", "accessibility_not_enabled")
                val sent = svc.tapText("Send")
                JSONObject().put("result", if (sent) "sent" else "send_button_not_found")
            }
            "CANCEL" -> {
                lastPendingTarget = null
                lastPendingMessage = null
                JSONObject().put("result", "cancelled")
            }
            else -> JSONObject()
                .put("result", "status")
                .put("pending_target", lastPendingTarget ?: "")
        }
    }
}
