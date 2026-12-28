package com.Lia.assistant.core

import android.content.Context
import com.Lia.assistant.data.NovaPreferences
import com.Lia.assistant.voice.AppCategory
import com.Lia.assistant.voice.IncomingMessageClassifier
import com.Lia.assistant.voice.MessageRiskLevel
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class AssistantReplyTone(val labelHindi: String) {
    FORMAL("औपचारिक"),
    FRIENDLY("दोस्ताना");

    companion object {
        fun fromStored(raw: String): AssistantReplyTone =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FORMAL
    }
}

enum class AssistantReplyAction {
    SEND,
    WRAP_UP,
    SKIP_AND_ALERT,
    SKIP_SILENT
}

data class MessageAssistantConfig(
    val allowedApps: Set<String> = setOf("WhatsApp"),
    val blockedSenders: List<String> = emptyList(),
    val vipSenders: List<String> = emptyList(),
    val urgentKeywords: List<String> = emptyList(),
    val allowStrangers: Boolean = false,
    val sessionMinutes: Int = 5, // Default 5 min inside 5-10 min window
    val tone: AssistantReplyTone = AssistantReplyTone.FORMAL,
    val replyLanguage: String = "AUTO", // AUTO, HI, EN
    val sleepUrgentOnly: Boolean = true,
    val meetingUrgentOnly: Boolean = false,
    val customNote: String = ""
)

data class AssistantThreadSession(
    val appLabel: String,
    val sender: String,
    val startedAtMs: Long,
    val lastMessageAtMs: Long,
    val disclosedAssistant: Boolean,
    val wrappedUp: Boolean,
    val turns: Int
)

data class MessageReportEntry(
    val id: String,
    val appLabel: String,
    val sender: String,
    val incomingText: String,
    val assistantReply: String,
    val riskLevel: MessageRiskLevel,
    val nextStepHindi: String,
    val timestampMs: Long,
    val dateKeyIst: String,
    val isReplied: Boolean,
    val isVip: Boolean = false
)

data class ReplyDecision(
    val action: AssistantReplyAction,
    val replyText: String = "",
    val riskLevel: MessageRiskLevel = MessageRiskLevel.NORMAL,
    val nextStepHindi: String = "जितेंद्र जी लौटकर देखेंगे",
    val alertOwnerNow: Boolean = false
)

/**
 * Core brain for Jitendra's personal message assistant:
 * - Tracks 5–10 minute conversation windows per (app, sender)
 * - Discloses assistant identity ONCE on the first reply, never repeats unless asked
 * - Always tells the truth if directly asked "are you human?"
 * - Never promises money/meetings/decisions or shares OTP/PIN/password/bank/private info
 * - Builds crisp 5-line Hindi summaries sorted urgency-first for Jitendra
 */
object MessageAssistantStore {
    const val MAX_REPORTS = 80
    private const val CROSS_APP_DEDUPE_MS = 2 * 60_000L

    private val lock = Any()
    private val sessions = mutableMapOf<String, AssistantThreadSession>()
    private val recentRepliesBySenderMsg = mutableMapOf<String, Long>()

    fun threadKey(appLabel: String, sender: String): String =
        "${appLabel.trim().lowercase(Locale.ROOT)}|${sender.trim().lowercase(Locale.ROOT)}"

    fun dedupeKey(sender: String, incomingText: String): String =
        "${sender.trim().lowercase(Locale.ROOT)}|${incomingText.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")}"

    fun evaluateAndCompose(
        appLabel: String,
        category: AppCategory,
        sender: String,
        incomingText: String,
        canQuickReply: Boolean,
        awayEnabled: Boolean,
        config: MessageAssistantConfig,
        nowMs: Long = System.currentTimeMillis()
    ): ReplyDecision {
        val risk = IncomingMessageClassifier.classifyRisk(incomingText, category, config.urgentKeywords)
        val isVip = config.vipSenders.any { sender.contains(it, ignoreCase = true) }
        val isBlocked = config.blockedSenders.any { sender.contains(it, ignoreCase = true) }
        val isUnknown = IncomingMessageClassifier.isLikelyUnknownNumber(sender)
        val lang = when (config.replyLanguage.uppercase(Locale.ROOT)) {
            "HI" -> "hi"
            "EN" -> "en"
            else -> IncomingMessageClassifier.detectLanguageCode(incomingText)
        }

        val immediateAlert = isVip ||
            risk == MessageRiskLevel.THREAT_OR_ABUSE ||
            risk == MessageRiskLevel.URGENT ||
            risk == MessageRiskLevel.SENSITIVE_MONEY_OTP

        // 1. Always alert and NEVER auto-reply on threats, bank/OTP/money, scams, links, private info, or non-chat apps
        if (risk == MessageRiskLevel.THREAT_OR_ABUSE) {
            return ReplyDecision(
                action = AssistantReplyAction.SKIP_AND_ALERT,
                riskLevel = risk,
                nextStepHindi = "तुरंत संदेश जाँचें और सुरक्षित कदम उठाएँ।",
                alertOwnerNow = true
            )
        }
        if (risk == MessageRiskLevel.SENSITIVE_MONEY_OTP) {
            return ReplyDecision(
                action = AssistantReplyAction.SKIP_AND_ALERT,
                riskLevel = risk,
                nextStepHindi = "पैसे/OTP/बैंक से जुड़ा संदेश है — खुद ही जवाब दें।",
                alertOwnerNow = true
            )
        }
        if (risk == MessageRiskLevel.SCAM_OR_SPAM || risk == MessageRiskLevel.LINK_WARNING) {
            return ReplyDecision(
                action = AssistantReplyAction.SKIP_AND_ALERT,
                riskLevel = risk,
                nextStepHindi = "लिंक/संदेश पर क्लिक न करें — पहले जाँचें।",
                alertOwnerNow = true
            )
        }
        if (risk == MessageRiskLevel.PERSONAL_PRIVATE) {
            return ReplyDecision(
                action = AssistantReplyAction.SKIP_AND_ALERT,
                riskLevel = risk,
                nextStepHindi = "निजी जानकारी माँगी गई है — खुद तय करें।",
                alertOwnerNow = immediateAlert
            )
        }
        if (IncomingMessageClassifier.isAbusiveOrSpamComment(incomingText)) {
            return ReplyDecision(
                action = AssistantReplyAction.SKIP_SILENT,
                riskLevel = MessageRiskLevel.SCAM_OR_SPAM,
                nextStepHindi = "स्पैम/अनचाहा कमेंट अलग रखा गया।",
                alertOwnerNow = false
            )
        }
        if (!category.allowAutoReplyByPolicy || !canQuickReply || !awayEnabled) {
            return ReplyDecision(
                action = if (immediateAlert) AssistantReplyAction.SKIP_AND_ALERT else AssistantReplyAction.SKIP_SILENT,
                riskLevel = risk,
                nextStepHindi = if (immediateAlert) "तुरंत देख लें / कॉल करें।" else "फ़ुर्सत में जवाब दें।",
                alertOwnerNow = immediateAlert
            )
        }
        if (appLabel !in config.allowedApps) {
            return ReplyDecision(
                action = if (immediateAlert) AssistantReplyAction.SKIP_AND_ALERT else AssistantReplyAction.SKIP_SILENT,
                riskLevel = risk,
                nextStepHindi = "इस ऐप के लिए ऑटो-जवाब बंद है — अनुमति या जवाब दें।",
                alertOwnerNow = immediateAlert
            )
        }
        if (isBlocked) {
            return ReplyDecision(
                action = AssistantReplyAction.SKIP_SILENT,
                riskLevel = risk,
                nextStepHindi = "रोकी गई सूची का संदेश।",
                alertOwnerNow = false
            )
        }
        if (isUnknown && !config.allowStrangers) {
            return ReplyDecision(
                action = AssistantReplyAction.SKIP_AND_ALERT,
                riskLevel = risk,
                nextStepHindi = "अजनबी नंबर है — आपकी इजाज़त बिना जवाब नहीं भेजा गया।",
                alertOwnerNow = true
            )
        }
        if (risk == MessageRiskLevel.URGENT) {
            return ReplyDecision(
                action = AssistantReplyAction.SKIP_AND_ALERT,
                riskLevel = risk,
                nextStepHindi = "ज़रूरी बात है — जितेंद्र जी तुरंत संपर्क करें।",
                alertOwnerNow = true
            )
        }

        synchronized(lock) {
            // 2. Cross-app duplicate check (same sender + same text within 2 min)
            val dKey = dedupeKey(sender, incomingText)
            val prevSame = recentRepliesBySenderMsg[dKey]
            if (prevSame != null && (nowMs - prevSame) < CROSS_APP_DEDUPE_MS) {
                return ReplyDecision(
                    action = AssistantReplyAction.SKIP_SILENT,
                    riskLevel = risk,
                    nextStepHindi = "एक जैसा संदेश पहले ही संभाला जा चुका है।",
                    alertOwnerNow = false
                )
            }

            // 3. 5–10 min conversation session tracking
            val tKey = threadKey(appLabel, sender)
            val windowMs = config.sessionMinutes.coerceIn(5, 10) * 60_000L
            val existing = sessions[tKey]
            val current = if (existing == null || (nowMs - existing.lastMessageAtMs) > (windowMs * 3)) {
                AssistantThreadSession(
                    appLabel = appLabel,
                    sender = sender,
                    startedAtMs = nowMs,
                    lastMessageAtMs = nowMs,
                    disclosedAssistant = false,
                    wrappedUp = false,
                    turns = 0
                )
            } else {
                existing
            }

            if (current.wrappedUp) {
                return ReplyDecision(
                    action = AssistantReplyAction.SKIP_SILENT,
                    riskLevel = risk,
                    nextStepHindi = "बातचीत समेट दी गई है — अब आप खुद जवाब दें।",
                    alertOwnerNow = isVip
                )
            }

            val elapsed = nowMs - current.startedAtMs
            val isHumanAsk = IncomingMessageClassifier.isHumanIdentityQuestion(incomingText)
            val isPromiseAsk = IncomingMessageClassifier.isMeetingOrPromiseRequest(incomingText)
            val isMissedCall = IncomingMessageClassifier.isMissedCallText(incomingText)

            val reply: String
            val action: AssistantReplyAction
            val markDisclosed: Boolean
            val markWrapped: Boolean

            when {
                elapsed >= windowMs && current.turns > 0 -> {
                    reply = if (lang == "en") {
                        "Thank you for waiting. Jitendra ji will reply directly once free."
                    } else {
                        "बात करने के लिए धन्यवाद। जितेंद्र जी लौटकर खुद आपसे जवाब देंगे।"
                    }
                    action = AssistantReplyAction.WRAP_UP
                    markDisclosed = current.disclosedAssistant
                    markWrapped = true
                }
                !current.disclosedAssistant -> {
                    reply = buildFirstReply(lang, config.tone, isHumanAsk, isPromiseAsk, isMissedCall, config.customNote)
                    action = AssistantReplyAction.SEND
                    markDisclosed = true
                    markWrapped = false
                }
                isHumanAsk -> {
                    reply = if (lang == "en") {
                        "Yes, honestly I am Jitendra ji's AI assistant, not human. He will reply himself soon."
                    } else {
                        "जी सच कहूँ तो मैं जितेंद्र जी की AI असिस्टेंट हूँ, इंसान नहीं। वे लौटकर खुद बात करेंगे।"
                    }
                    action = AssistantReplyAction.SEND
                    markDisclosed = true
                    markWrapped = false
                }
                isPromiseAsk -> {
                    reply = if (lang == "en") {
                        "I cannot confirm times or promises on Jitendra ji's behalf. He will confirm himself."
                    } else {
                        "मैं जितेंद्र जी की तरफ़ से समय या वादा पक्का नहीं कर सकती। वे खुद ही बताएँगे।"
                    }
                    action = AssistantReplyAction.SEND
                    markDisclosed = true
                    markWrapped = false
                }
                else -> {
                    val lower = incomingText.trim().lowercase(Locale.ROOT)
                    val isGreeting = lower.contains("नमस्ते") || lower.contains("namaste") ||
                        lower == "hi" || lower == "hello" || lower.contains("प्रणाम")
                    reply = if (lang == "en") {
                        if (isGreeting) "Hello! I'm Jitendra's AI assistant. How can I help? I'll tell him everything you say."
                        else "Noted. I'll pass this message to Jitendra ji and he will get back to you."
                    } else {
                        if (isGreeting) {
                            "नमस्ते जी! बताइए क्या काम था? मैं जितेंद्र जी को आपका पूरा संदेश बता दूँगी।"
                        } else if (config.tone == AssistantReplyTone.FRIENDLY) {
                            "जी ठीक है, मैंने नोट कर लिया है। जितेंद्र जी आते ही पूरा पढ़ लेंगे।"
                        } else {
                            "जी, मैंने आपका संदेश नोट कर लिया है। जितेंद्र जी खुद लौटकर जवाब देंगे।"
                        }
                    }
                    action = AssistantReplyAction.SEND
                    markDisclosed = true
                    markWrapped = false
                }
            }

            sessions[tKey] = current.copy(
                lastMessageAtMs = nowMs,
                disclosedAssistant = markDisclosed,
                wrappedUp = markWrapped,
                turns = current.turns + 1
            )
            recentRepliesBySenderMsg[dKey] = nowMs
            // prune stale dedupe entries
            recentRepliesBySenderMsg.entries.removeAll { (nowMs - it.value) > CROSS_APP_DEDUPE_MS * 2 }

            return ReplyDecision(
                action = action,
                replyText = reply,
                riskLevel = risk,
                nextStepHindi = if (markWrapped) "बातचीत समेट ली गई — अब आप जवाब दें।" else "संदेश नोट है, लौटकर देख लें।",
                alertOwnerNow = isVip
            )
        }
    }

    private fun buildFirstReply(
        lang: String,
        tone: AssistantReplyTone,
        isHumanAsk: Boolean,
        isPromiseAsk: Boolean,
        isMissedCall: Boolean,
        customNote: String
    ): String {
        val note = customNote.trim().take(60)
        if (lang == "en") {
            val base = "Hi, I'm Jitendra ji's AI assistant. He is currently unavailable and will reply once back."
            return when {
                isHumanAsk -> "Honestly, I'm Jitendra ji's AI assistant, not a human. He'll reply himself soon."
                isPromiseAsk -> "$base I can't confirm times or promises on his behalf."
                isMissedCall -> "$base May I note what this call was regarding?"
                note.isNotEmpty() -> "$base $note"
                else -> base
            }
        }
        val base = if (tone == AssistantReplyTone.FRIENDLY) {
            "नमस्ते, मैं जितेंद्र जी की असिस्टेंट हूँ। वे अभी थोड़ा व्यस्त हैं — बताइए क्या काम था, मैं उन्हें बता दूँगी।"
        } else {
            "नमस्ते, मैं जितेंद्र जी की असिस्टेंट हूँ। वे अभी व्यस्त हैं — अपना संदेश बता दीजिए, मैं उन्हें पूरा बता दूँगी।"
        }
        return when {
            isHumanAsk -> "नमस्ते, सच बताऊँ तो मैं जितेंद्र जी की AI असिस्टेंट हूँ, इंसान नहीं। वे लौटकर खुद जवाब देंगे।"
            isPromiseAsk -> "$base मैं समय या वादा पक्का नहीं कर सकती।"
            isMissedCall -> "$base क्या काम था, बता दीजिए मैं नोट कर लूँगी।"
            note.isNotEmpty() -> "$base $note"
            else -> base
        }
    }

    fun resetSessionsForOwnerReturn() {
        synchronized(lock) {
            sessions.clear()
        }
    }

    fun buildCompactSummaryHindi(entry: MessageReportEntry): String {
        val sentText = entry.assistantReply.ifBlank { "कोई जवाब नहीं भेजा गया" }
        return buildString {
            append("किसने: ").append(entry.sender).append('\n')
            append("ऐप: ").append(entry.appLabel).append(" (").append(entry.riskLevel.labelHindi).append(")\n")
            append("क्या कहा: ").append(entry.incomingText.take(80)).append('\n')
            append("असिस्टेंट: ").append(sentText.take(80)).append('\n')
            append("अगला कदम: ").append(entry.nextStepHindi)
        }
    }

    fun sortUrgencyFirst(entries: List<MessageReportEntry>): List<MessageReportEntry> =
        entries.sortedWith(
            compareByDescending<MessageReportEntry> { it.isVip }
                .thenByDescending { it.riskLevel.priority }
                .thenByDescending { it.timestampMs }
        )

    fun buildDailySummaryHindi(entries: List<MessageReportEntry>, dateKeyIst: String): String {
        val today = if (dateKeyIst.isBlank()) entries else entries.filter { it.dateKeyIst == dateKeyIst }
        if (today.isEmpty()) return "आज अभी तक कोई नया संदेश दर्ज नहीं हुआ है।"
        val replied = today.count { it.isReplied }
        val unanswered = today.size - replied
        val urgent = today.count {
            it.riskLevel == MessageRiskLevel.URGENT ||
                it.riskLevel == MessageRiskLevel.SENSITIVE_MONEY_OTP ||
                it.riskLevel == MessageRiskLevel.THREAT_OR_ABUSE ||
                it.isVip
        }
        val top = sortUrgencyFirst(today).take(3)
            .joinToString("; ") { "${it.sender} (${it.appLabel}): ${it.incomingText.take(32)}" }
        return "आज कुल ${today.size} संदेश — $replied को जवाब दिया, $unanswered बाकी, $urgent ज़रूरी/चेतावनी। प्रमुख: $top"
    }

    fun searchReports(entries: List<MessageReportEntry>, query: String): List<MessageReportEntry> {
        val q = query.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) return sortUrgencyFirst(entries)
        return sortUrgencyFirst(
            entries.filter {
                it.sender.lowercase(Locale.ROOT).contains(q) ||
                    it.appLabel.lowercase(Locale.ROOT).contains(q) ||
                    it.incomingText.lowercase(Locale.ROOT).contains(q) ||
                    it.dateKeyIst.contains(q) ||
                    it.riskLevel.labelHindi.lowercase(Locale.ROOT).contains(q)
            }
        )
    }

    fun appendReport(existing: List<MessageReportEntry>, entry: MessageReportEntry): List<MessageReportEntry> =
        (listOf(entry) + existing).take(MAX_REPORTS)

    fun loadConfig(context: Context): MessageAssistantConfig {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.MSG_ASSISTANT_CONFIG_JSON, "{}")
        return runCatching {
            val obj = JSONObject(raw)
            val apps = jsonArrayToList(obj.optJSONArray("allowed_apps")).toSet()
                .ifEmpty { setOf("WhatsApp") }
            MessageAssistantConfig(
                allowedApps = apps,
                blockedSenders = jsonArrayToList(obj.optJSONArray("blocked_senders")),
                vipSenders = jsonArrayToList(obj.optJSONArray("vip_senders")),
                urgentKeywords = jsonArrayToList(obj.optJSONArray("urgent_keywords")),
                allowStrangers = obj.optBoolean("allow_strangers", false),
                sessionMinutes = obj.optInt("session_minutes", 7).coerceIn(5, 10),
                tone = AssistantReplyTone.fromStored(obj.optString("tone", "FORMAL")),
                replyLanguage = obj.optString("reply_language", "AUTO"),
                sleepUrgentOnly = obj.optBoolean("sleep_urgent_only", true),
                meetingUrgentOnly = obj.optBoolean("meeting_urgent_only", false),
                customNote = obj.optString("custom_note", "")
            )
        }.getOrDefault(MessageAssistantConfig())
    }

    fun saveConfig(context: Context, config: MessageAssistantConfig) {
        val obj = JSONObject()
            .put("allowed_apps", JSONArray(config.allowedApps.toList()))
            .put("blocked_senders", JSONArray(config.blockedSenders))
            .put("vip_senders", JSONArray(config.vipSenders))
            .put("urgent_keywords", JSONArray(config.urgentKeywords))
            .put("allow_strangers", config.allowStrangers)
            .put("session_minutes", config.sessionMinutes.coerceIn(5, 10))
            .put("tone", config.tone.name)
            .put("reply_language", config.replyLanguage)
            .put("sleep_urgent_only", config.sleepUrgentOnly)
            .put("meeting_urgent_only", config.meetingUrgentOnly)
            .put("custom_note", config.customNote.take(80))
        NovaPreferences.putString(context, NovaPreferences.Keys.MSG_ASSISTANT_CONFIG_JSON, obj.toString())
    }

    fun recordReport(context: Context, entry: MessageReportEntry) {
        val updated = appendReport(loadReports(context), entry)
        saveReports(context, updated)
    }

    fun loadReports(context: Context): List<MessageReportEntry> {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.MSG_ASSISTANT_REPORTS_JSON, "[]")
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val risk = runCatching {
                        MessageRiskLevel.valueOf(o.optString("r", "NORMAL"))
                    }.getOrDefault(MessageRiskLevel.NORMAL)
                    add(
                        MessageReportEntry(
                            id = o.optString("id"),
                            appLabel = o.optString("a"),
                            sender = o.optString("s"),
                            incomingText = o.optString("in"),
                            assistantReply = o.optString("out"),
                            riskLevel = risk,
                            nextStepHindi = o.optString("n"),
                            timestampMs = o.optLong("t", 0L),
                            dateKeyIst = o.optString("d"),
                            isReplied = o.optBoolean("rep", false),
                            isVip = o.optBoolean("vip", false)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun clearReports(context: Context) {
        NovaPreferences.putString(context, NovaPreferences.Keys.MSG_ASSISTANT_REPORTS_JSON, "[]")
    }

    private fun saveReports(context: Context, list: List<MessageReportEntry>) {
        val arr = JSONArray()
        list.take(MAX_REPORTS).forEach { e ->
            arr.put(
                JSONObject()
                    .put("id", e.id)
                    .put("a", e.appLabel)
                    .put("s", e.sender)
                    .put("in", e.incomingText.take(200))
                    .put("out", e.assistantReply.take(200))
                    .put("r", e.riskLevel.name)
                    .put("n", e.nextStepHindi.take(120))
                    .put("t", e.timestampMs)
                    .put("d", e.dateKeyIst)
                    .put("rep", e.isReplied)
                    .put("vip", e.isVip)
            )
        }
        NovaPreferences.putString(context, NovaPreferences.Keys.MSG_ASSISTANT_REPORTS_JSON, arr.toString())
    }

    private fun jsonArrayToList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val s = arr.optString(i).trim()
                if (s.isNotEmpty()) add(s)
            }
        }
    }
}
