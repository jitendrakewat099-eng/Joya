package com.Lia.assistant.agent.whatsapp

import android.app.Notification
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.Lia.assistant.action.CommIntents
import com.Lia.assistant.action.ContactResolver
import com.Lia.assistant.action.NovaAccessibilityService
import com.Lia.assistant.voice.IncomingMediaType
import com.Lia.assistant.voice.IncomingMessageClassifier
import com.Lia.assistant.voice.SingleSendGuard
import org.json.JSONArray
import org.json.JSONObject

data class UnreadMessageEntry(
    val sender: String,
    val text: String,
    val postedAtMs: Long,
    val appLabel: String = "WhatsApp",
    val packageName: String = "com.whatsapp",
    val mediaType: IncomingMediaType = IncomingMediaType.TEXT,
    val sensitive: Boolean = false,
    val replyAction: Notification.Action? = null,
    val remoteInput: RemoteInput? = null
)

class LiaNotificationListenerService : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val pkg = sbn?.packageName ?: return
        val appLabel = IncomingMessageClassifier.appLabelForPackage(pkg) ?: return
        val notification = sbn.notification ?: return
        val extras = notification.extras ?: return
        val title = extras.getCharSequence("android.title")?.toString()?.trim().orEmpty()
        val text = (extras.getCharSequence("android.bigText") ?: extras.getCharSequence("android.text"))
            ?.toString()?.trim().orEmpty()
        if (title.isEmpty() || text.isEmpty()) return

        var foundAction: Notification.Action? = null
        var foundInput: RemoteInput? = null
        notification.actions?.forEach { action ->
            val input = action.remoteInputs?.firstOrNull()
            if (foundAction == null && input != null) {
                foundAction = action
                foundInput = input
            }
        }

        val entry = UnreadMessageEntry(
            sender = title,
            text = text,
            postedAtMs = sbn.postTime,
            appLabel = appLabel,
            packageName = pkg,
            mediaType = IncomingMessageClassifier.detectMediaType(text),
            sensitive = IncomingMessageClassifier.isSensitiveMessage(text),
            replyAction = foundAction,
            remoteInput = foundInput
        )
        WhatsAppUnreadStore.add(entry)
        com.Lia.assistant.voice.ZoyaGlowController.triggerForNotificationPackage(pkg, "$appLabel · $title")

        val isWhatsApp = pkg.contains("whatsapp", ignoreCase = true)
        val awayOn = com.Lia.assistant.data.NovaPreferences.getBoolean(
            this,
            com.Lia.assistant.data.NovaPreferences.Keys.AWAY_MODE_ENABLED,
            false
        )
        val autoReplyOn = com.Lia.assistant.data.NovaPreferences.getBoolean(
            this,
            com.Lia.assistant.data.NovaPreferences.Keys.WHATSAPP_AUTO_REPLY_ENABLED,
            false
        )
        if (isWhatsApp && awayOn && autoReplyOn && !entry.sensitive && entry.replyAction != null && entry.remoteInput != null) {
            if (com.Lia.assistant.voice.AutoReplyGuard.tryAcquire(title, text)) {
                val sent = WhatsAppUnreadStore.sendNotificationReply(
                    this,
                    entry,
                    com.Lia.assistant.voice.AutoReplyGuard.DEFAULT_FIXED_REPLY
                )
                if (sent) {
                    com.Lia.assistant.voice.ZoyaGlowController.triggerAlert(
                        "auto_reply_sent",
                        "Auto-reply: ${title.take(14)}",
                        holdMs = 4_000L
                    )
                }
            }
        }
    }
}

object WhatsAppUnreadStore {
    private val entries = ArrayDeque<UnreadMessageEntry>()

    @Synchronized
    fun add(entry: UnreadMessageEntry) {
        entries.removeAll {
            it.appLabel == entry.appLabel &&
                it.sender.equals(entry.sender, ignoreCase = true) &&
                it.text == entry.text
        }
        entries.addFirst(entry)
        while (entries.size > 40) entries.removeLast()
    }

    @Synchronized
    fun list(): List<UnreadMessageEntry> = entries.toList()

    @Synchronized
    fun listForApp(appFilter: String?): List<UnreadMessageEntry> {
        val clean = appFilter?.trim()?.lowercase().orEmpty()
        if (clean.isEmpty() || clean == "all") return entries.toList()
        return entries.filter { it.appLabel.lowercase().contains(clean) }
    }

    @Synchronized
    fun findForReply(sender: String, appFilter: String? = null): UnreadMessageEntry? {
        val s = sender.trim().lowercase()
        val a = appFilter?.trim()?.lowercase().orEmpty()
        return entries.firstOrNull { e ->
            e.sender.lowercase().contains(s) &&
                (a.isEmpty() || a == "all" || e.appLabel.lowercase().contains(a)) &&
                e.replyAction != null && e.remoteInput != null
        }
    }

    @Synchronized
    fun clear() = entries.clear()

    fun sendNotificationReply(context: Context, entry: UnreadMessageEntry, replyText: String): Boolean {
        val action = entry.replyAction ?: return false
        val remoteInput = entry.remoteInput ?: return false
        val intent = Intent()
        val bundle = Bundle().apply {
            putCharSequence(remoteInput.resultKey, replyText)
        }
        RemoteInput.addResultsToIntent(arrayOf(remoteInput), intent, bundle)
        return runCatching {
            action.actionIntent.send(context, 0, intent)
            true
        }.getOrDefault(false)
    }

    fun toJsonArray(items: List<UnreadMessageEntry>): JSONArray = JSONArray().apply {
        items.forEach { e ->
            put(
                JSONObject()
                    .put("app", e.appLabel)
                    .put("sender", e.sender)
                    .put("text", e.text)
                    .put("media_type", e.mediaType.labelHindi)
                    .put("sensitive", e.sensitive)
                    .put("can_quick_reply", e.replyAction != null && e.remoteInput != null)
            )
        }
    }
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
                val items = WhatsAppUnreadStore.listForApp("whatsapp")
                JSONObject().put("result", "ok").put("unread", WhatsAppUnreadStore.toJsonArray(items))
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

    suspend fun control(args: JSONObject): JSONObject {
        val cmd = args.optString("command").trim().uppercase()
        return when (cmd) {
            "CONFIRM" -> {
                val svc = NovaAccessibilityService.instance
                    ?: return JSONObject().put("result", "accessibility_not_enabled")
                val target = lastPendingTarget.orEmpty()
                val msg = lastPendingMessage.orEmpty()
                if (msg.isNotBlank() && !SingleSendGuard.shared.tryAcquireSend("whatsapp", target, msg)) {
                    return JSONObject()
                        .put("result", "already_sent_once")
                        .put("contact", target)
                        .put("note", "Duplicate send blocked so this message is sent only once.")
                }
                val verify = svc.tapSendAndVerify(msg)
                if (!verify.optBoolean("verified_sent", false) && msg.isNotBlank()) {
                    SingleSendGuard.shared.releaseSend("whatsapp", target, msg)
                } else {
                    lastPendingTarget = null
                    lastPendingMessage = null
                }
                verify.put("contact", target)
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
