package com.Lia.assistant.agent.whatsapp

import android.app.Notification
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.Lia.assistant.action.CommIntents
import com.Lia.assistant.action.ContactResolver
import com.Lia.assistant.action.NovaAccessibilityService
import com.Lia.assistant.voice.AppCategory
import com.Lia.assistant.voice.IdentityResponder
import com.Lia.assistant.voice.IncomingMediaType
import com.Lia.assistant.voice.IncomingMessageAlert
import com.Lia.assistant.voice.IncomingMessageClassifier
import com.Lia.assistant.voice.IncomingMessageEventBus
import com.Lia.assistant.voice.SingleSendGuard
import com.Lia.assistant.voice.VoiceSessionManager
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
    companion object {
        fun isEnabled(context: Context): Boolean =
            runCatching {
                NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
            }.getOrDefault(false)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val pkg = sbn?.packageName ?: return
        if (pkg == packageName) return
        val notification = sbn.notification ?: return
        // Skip grouped summary placeholders ("3 new messages") so we only capture real messages
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val category = IncomingMessageClassifier.categoryForPackage(pkg)
        val appLabel = IncomingMessageClassifier.appLabelForPackage(pkg) ?: return
        val extras = notification.extras ?: return

        val (title, text) = extractLatestSenderAndText(notification, extras)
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
            sensitive = IncomingMessageClassifier.isSensitiveMessage(text) ||
                category == com.Lia.assistant.voice.AppCategory.FINANCE_SENSITIVE,
            replyAction = foundAction,
            remoteInput = foundInput
        )
        WhatsAppUnreadStore.add(entry)
        com.Lia.assistant.voice.ZoyaGlowController.triggerForNotificationPackage(pkg, "$appLabel · $title")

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
        val config = com.Lia.assistant.core.MessageAssistantStore.loadConfig(this)
        val canReply = entry.replyAction != null && entry.remoteInput != null
        val decision = com.Lia.assistant.core.MessageAssistantStore.evaluateAndCompose(
            appLabel = appLabel,
            category = category,
            sender = title,
            incomingText = text,
            canQuickReply = canReply,
            awayEnabled = awayOn && autoReplyOn,
            config = config,
            nowMs = sbn.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()
        )

        var sentReply = ""
        var replied = false
        if ((decision.action == com.Lia.assistant.core.AssistantReplyAction.SEND ||
                decision.action == com.Lia.assistant.core.AssistantReplyAction.WRAP_UP) &&
            decision.replyText.isNotBlank() &&
            com.Lia.assistant.voice.AutoReplyGuard.tryAcquire("$appLabel|$title", text)
        ) {
            replied = WhatsAppUnreadStore.sendNotificationReply(this, entry, decision.replyText)
            if (replied) {
                sentReply = decision.replyText
                com.Lia.assistant.voice.ZoyaGlowController.triggerAlert(
                    "auto_reply_sent",
                    "$appLabel: ${title.take(12)}",
                    holdMs = 4_000L
                )
            }
        }

        val nightNow = runCatching {
            val h = java.time.ZonedDateTime.now(com.Lia.assistant.core.IstTimeHelper.IST_ZONE).hour
            h >= 22 || h <= 6
        }.getOrDefault(false)
        val isVeryUrgent = decision.riskLevel == com.Lia.assistant.voice.MessageRiskLevel.THREAT_OR_ABUSE ||
            decision.riskLevel == com.Lia.assistant.voice.MessageRiskLevel.URGENT ||
            decision.riskLevel == com.Lia.assistant.voice.MessageRiskLevel.SENSITIVE_MONEY_OTP
        val quietAllowed = !config.sleepUrgentOnly || !nightNow || isVeryUrgent
        val notSilenced = quietAllowed && !com.Lia.assistant.voice.QuietModeController.isSilencedNow()

        val ownerRaw = com.Lia.assistant.data.NovaPreferences.getString(
            this,
            com.Lia.assistant.data.NovaPreferences.Keys.USER_NAME,
            IdentityResponder.DEFAULT_OWNER_NAME
        ).ifBlank { IdentityResponder.DEFAULT_OWNER_NAME }
        val ownerHindi = IdentityResponder.hindiDisplayName(ownerRaw, "Jitendra", "जितेंद्र")

        val autoReadAll = com.Lia.assistant.data.NovaPreferences.getBoolean(
            this,
            com.Lia.assistant.data.NovaPreferences.Keys.AUTO_READ_ALL_NOTIFICATIONS,
            false
        )
        // Strict user preference: never read incoming messages/notifications aloud automatically
        // unless the user explicitly enables AUTO_READ_ALL_NOTIFICATIONS in Power Hub.
        val shouldAnnounce = autoReadAll
        val alert = IncomingMessageAlert(
            appLabel = appLabel,
            sender = title,
            text = text,
            mediaTypeLabel = entry.mediaType.labelHindi,
            sensitive = entry.sensitive,
            riskLabelHindi = decision.riskLevel.labelHindi,
            canQuickReply = canReply,
            timestampMs = sbn.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()
        )

        if (decision.alertOwnerNow) {
            com.Lia.assistant.voice.ZoyaGlowController.triggerAlert(
                "critical_alert",
                "${decision.riskLevel.labelHindi}: ${title.take(12)}",
                holdMs = 6_000L,
                playChime = false
            )
        }

        if (shouldAnnounce && notSilenced && (!replied || autoReadAll)) {
            if (VoiceSessionManager.isActive.value) {
                IncomingMessageEventBus.emit(alert)
            } else {
                val spoken = IncomingMessageEventBus.formatSpokenAnnouncement(ownerHindi, alert)
                com.Lia.assistant.voice.LocalTtsFallback.speak(this, spoken)
            }
        }

        val todayKey = com.Lia.assistant.core.IstTimeHelper.currentIstJson().optString("date_iso", "")
        val isVip = config.vipSenders.any { title.contains(it, ignoreCase = true) }
        com.Lia.assistant.core.MessageAssistantStore.recordReport(
            this,
            com.Lia.assistant.core.MessageReportEntry(
                id = "${sbn.postTime}_${appLabel}_${title.hashCode()}",
                appLabel = appLabel,
                sender = title,
                incomingText = text,
                assistantReply = sentReply,
                riskLevel = decision.riskLevel,
                nextStepHindi = decision.nextStepHindi,
                timestampMs = sbn.postTime.takeIf { it > 0L } ?: System.currentTimeMillis(),
                dateKeyIst = todayKey,
                isReplied = replied,
                isVip = isVip
            )
        )
    }

    /**
     * Reads the newest real sender + text from MessagingStyle notifications first
     * (WhatsApp, Instagram DM, Telegram, Messenger, SMS), then falls back to bigText/text.
     */
    private fun extractLatestSenderAndText(
        notification: Notification,
        extras: Bundle
    ): Pair<String, String> {
        val style = runCatching {
            NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
        }.getOrNull()
        val lastMsg = style?.messages?.lastOrNull { !it.text.isNullOrBlank() }
        if (lastMsg != null) {
            val sender = lastMsg.person?.name?.toString()?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?: extras.getCharSequence("android.title")?.toString()?.trim().orEmpty()
            val body = lastMsg.text?.toString()?.trim().orEmpty()
            if (sender.isNotEmpty() && body.isNotEmpty()) {
                return sender to body
            }
        }
        val title = extras.getCharSequence("android.title")?.toString()?.trim().orEmpty()
        val text = (extras.getCharSequence("android.bigText") ?: extras.getCharSequence("android.text"))
            ?.toString()?.trim().orEmpty()
        return title to text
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
