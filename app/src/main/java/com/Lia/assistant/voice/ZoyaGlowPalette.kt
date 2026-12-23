package com.Lia.assistant.voice

import android.media.AudioManager
import android.media.ToneGenerator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class ZoyaGlowColor(
    val id: Int,
    val name: String,
    val hex: String,
    val colorArgb: Long,
    val alert: String
)

/**
 * Exact 28-color glow & alert palette for Zoya (`zoya_glow_palette_28`).
 * Drives both the animated border glow (`ZoyaOverlayScaffold`, `ListeningEdgeGlowBorder`)
 * and structured JSON action plans.
 */
object ZoyaGlowPalette {
    val ALL: List<ZoyaGlowColor> = listOf(
        ZoyaGlowColor(1, "Electric Cyan", "#00F0FF", 0xFF00F0FF, "touch_start_listening"),
        ZoyaGlowColor(2, "Cobalt Blue", "#0066FF", 0xFF0066FF, "wake_word_zoya"),
        ZoyaGlowColor(3, "Amber Gold", "#FFB000", 0xFFFFB000, "general_notification"),
        ZoyaGlowColor(4, "Emerald Green", "#00E676", 0xFF00E676, "whatsapp_reply"),
        ZoyaGlowColor(5, "Neon Mint", "#1DE9B6", 0xFF1DE9B6, "telegram_reply"),
        ZoyaGlowColor(6, "Magenta Pulse", "#FF2A85", 0xFFFF2A85, "instagram_dm"),
        ZoyaGlowColor(7, "Royal FB Blue", "#1877F2", 0xFF1877F2, "facebook_message"),
        ZoyaGlowColor(8, "Sky Ping", "#38BDF8", 0xFF38BDF8, "sms_message"),
        ZoyaGlowColor(9, "Coral Red", "#FF3B30", 0xFFFF3B30, "critical_alert"),
        ZoyaGlowColor(10, "Deep Indigo", "#2B1B6E", 0xFF2B1B6E, "good_night_mode"),
        ZoyaGlowColor(11, "Sunrise Peach", "#FF9E64", 0xFFFF9E64, "good_morning_mode"),
        ZoyaGlowColor(12, "Violet Aura", "#9D4EDD", 0xFF9D4EDD, "screen_tap"),
        ZoyaGlowColor(13, "Lemon Lime", "#C6FF00", 0xFFC6FF00, "swipe_automation"),
        ZoyaGlowColor(14, "Rose Quartz", "#F472B6", 0xFFF472B6, "call_alert"),
        ZoyaGlowColor(15, "Turquoise Wave", "#14B8A6", 0xFF14B8A6, "voice_transcription"),
        ZoyaGlowColor(16, "Crimson Flash", "#DC2626", 0xFFDC2626, "low_battery"),
        ZoyaGlowColor(17, "Ice White", "#F8FAFC", 0xFFF8FAFC, "torch_or_highlight"),
        ZoyaGlowColor(18, "Cyber Lime", "#84CC16", 0xFF84CC16, "charging_status"),
        ZoyaGlowColor(19, "Burnt Orange", "#EA580C", 0xFFEA580C, "alarm_reminder"),
        ZoyaGlowColor(20, "Lavender Mist", "#C084FC", 0xFFC084FC, "note_saved"),
        ZoyaGlowColor(21, "Teal Glow", "#0D9488", 0xFF0D9488, "location_trigger"),
        ZoyaGlowColor(22, "Hot Pink", "#EC4899", 0xFFEC4899, "vip_contact"),
        ZoyaGlowColor(23, "Sapphire Deep", "#1D4ED8", 0xFF1D4ED8, "system_sync"),
        ZoyaGlowColor(24, "Mustard Spark", "#EAB308", 0xFFEAB308, "email_alert"),
        ZoyaGlowColor(25, "Forest Neon", "#16A34A", 0xFF16A34A, "auto_reply_sent"),
        ZoyaGlowColor(26, "Plum Shadow", "#6B21A8", 0xFF6B21A8, "lock_screen_action"),
        ZoyaGlowColor(27, "Salmon Glow", "#FB7185", 0xFFFB7185, "confirmation_pending"),
        ZoyaGlowColor(28, "Midnight Silver", "#94A3B8", 0xFF94A3B8, "idle_standby")
    )

    private val byIdMap: Map<Int, ZoyaGlowColor> = ALL.associateBy { it.id }
    private val byAlertMap: Map<String, ZoyaGlowColor> = ALL.associateBy { it.alert }

    val IDLE: ZoyaGlowColor = byId(28)

    fun byId(id: Int): ZoyaGlowColor = byIdMap[id] ?: IDLE

    fun byAlert(alert: String): ZoyaGlowColor =
        byAlertMap[alert.trim().lowercase(Locale.ROOT)] ?: IDLE

    fun forAppPackage(pkg: String?): ZoyaGlowColor {
        val clean = pkg?.trim()?.lowercase(Locale.ROOT).orEmpty()
        return when {
            clean.contains("whatsapp") -> byAlert("whatsapp_reply")
            clean.contains("telegram") -> byAlert("telegram_reply")
            clean.contains("instagram") -> byAlert("instagram_dm")
            clean.contains("facebook.orca") || clean.contains("facebook.katana") ->
                byAlert("facebook_message")
            clean.contains("messaging") || clean.contains("mms") || clean.contains("sms") ->
                byAlert("sms_message")
            clean.contains("gmail") || clean.contains("mail") -> byAlert("email_alert")
            else -> byAlert("general_notification")
        }
    }

    fun detectGreetingOrWakeAlert(rawText: String): ZoyaGlowColor? {
        val lower = rawText.trim().lowercase(Locale.ROOT)
        if (lower.isEmpty()) return null
        return when {
            lower.contains("good morning") || lower.contains("गुड मॉर्निंग") ||
                lower.contains("सुप्रभात") || lower.contains("subah") -> byAlert("good_morning_mode")

            lower.contains("good night") || lower.contains("गुड नाइट") ||
                lower.contains("शुभ रात्रि") || lower.contains("so ja") -> byAlert("good_night_mode")

            lower.contains("hey zoya") || lower.contains("हे ज़ोया") ||
                lower.contains("हे जोया") || lower.contains("hello zoya") ||
                lower.contains("hi zoya") || lower.contains("ज़ोया") ||
                lower.contains("क्या कर रही हो") -> byAlert("wake_word_zoya")

            else -> null
        }
    }

    fun buildActionPlanJson(
        wakeWordDetected: Boolean,
        intent: String,
        targetApp: String,
        recipientOrTarget: String,
        glow: ZoyaGlowColor,
        voiceLine: String,
        requiresUserConfirmation: Boolean,
        steps: List<String> = emptyList()
    ): JSONObject = JSONObject()
        .put("wake_word_detected", wakeWordDetected)
        .put("intent", intent)
        .put("target_app", targetApp)
        .put("recipient_or_target", recipientOrTarget)
        .put("glow_color_index", glow.id)
        .put("glow_color_name", glow.name)
        .put("glow_hex", glow.hex)
        .put("voice_line", voiceLine)
        .put("requires_user_confirmation", requiresUserConfirmation)
        .put("steps", JSONArray(steps))
}

/**
 * Shared runtime state driving Zoya's 28-color edge glow sync and subtle clean audio feedback.
 */
object ZoyaGlowController {
    private val _activeGlow = MutableStateFlow(ZoyaGlowPalette.IDLE)
    val activeGlow: StateFlow<ZoyaGlowColor> = _activeGlow.asStateFlow()

    private val _activeLabel = MutableStateFlow("")
    val activeLabel: StateFlow<String> = _activeLabel.asStateFlow()

    private val _lastActionPlanJson = MutableStateFlow("")
    val lastActionPlanJson: StateFlow<String> = _lastActionPlanJson.asStateFlow()

    @Volatile
    private var lastTransientSetMs: Long = 0L

    @Volatile
    private var transientHoldMs: Long = 0L

    fun triggerAlert(
        alert: String,
        label: String = "",
        holdMs: Long = 0L,
        playChime: Boolean = false
    ) {
        val color = ZoyaGlowPalette.byAlert(alert)
        setGlow(color, label, holdMs, playChime)
    }

    fun setGlow(
        glow: ZoyaGlowColor,
        label: String = "",
        holdMs: Long = 0L,
        playChime: Boolean = false
    ) {
        _activeGlow.value = glow
        _activeLabel.value = label.ifBlank {
            if (glow.id == ZoyaGlowPalette.IDLE.id) "" else glow.name
        }
        lastTransientSetMs = System.currentTimeMillis()
        transientHoldMs = holdMs.coerceAtLeast(0L)
        if (playChime && !QuietModeController.isSilencedNow()) {
            playSubtleToneForGlow(glow)
        }
    }

    fun triggerForNotificationPackage(pkg: String?, senderOrLabel: String) {
        val color = ZoyaGlowPalette.forAppPackage(pkg)
        setGlow(color, senderOrLabel.take(24), holdMs = 4_500L, playChime = false)
    }

    fun recordActionPlan(plan: JSONObject) {
        _lastActionPlanJson.value = plan.toString()
        val id = plan.optInt("glow_color_index", ZoyaGlowPalette.IDLE.id)
        val color = ZoyaGlowPalette.byId(id)
        val target = plan.optString("recipient_or_target").ifBlank { plan.optString("target_app") }
        setGlow(color, target.take(24), holdMs = 4_000L, playChime = false)
    }

    fun canOverrideWithStateGlow(nowMs: Long = System.currentTimeMillis()): Boolean {
        if (transientHoldMs <= 0L) return true
        return (nowMs - lastTransientSetMs) >= transientHoldMs
    }

    fun resetToIdle() {
        transientHoldMs = 0L
        lastTransientSetMs = 0L
        _activeGlow.value = ZoyaGlowPalette.IDLE
        _activeLabel.value = ""
    }

    private fun playSubtleToneForGlow(glow: ZoyaGlowColor) {
        val toneType = when (glow.id) {
            2, 11 -> ToneGenerator.TONE_PROP_BEEP
            9, 16 -> ToneGenerator.TONE_SUP_ERROR
            14 -> ToneGenerator.TONE_PROP_BEEP2
            else -> ToneGenerator.TONE_PROP_ACK
        }
        runCatching {
            val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 24)
            tg.startTone(toneType, 90)
            Thread {
                runCatching { Thread.sleep(130L) }
                runCatching { tg.release() }
            }.start()
        }
    }
}
