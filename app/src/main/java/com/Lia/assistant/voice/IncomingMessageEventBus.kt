package com.Lia.assistant.voice

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

data class IncomingMessageAlert(
    val appLabel: String,
    val sender: String,
    val text: String,
    val mediaTypeLabel: String,
    val sensitive: Boolean,
    val riskLabelHindi: String,
    val canQuickReply: Boolean,
    val timestampMs: Long
)

/**
 * In-process event bus so the Direct-flavor NotificationListenerService can immediately
 * announce incoming chats/messages during an active live VoiceSessionManager session.
 */
object IncomingMessageEventBus {
    private val _alerts = MutableSharedFlow<IncomingMessageAlert>(extraBufferCapacity = 16)
    val alerts: SharedFlow<IncomingMessageAlert> = _alerts.asSharedFlow()

    fun emit(alert: IncomingMessageAlert) {
        _alerts.tryEmit(alert)
    }

    /**
     * Produces a safe, concise Hindi announcement string.
     * Never reads sensitive OTP, bank, UPI, or password text aloud.
     */
    fun formatSpokenAnnouncement(
        ownerHindi: String,
        alert: IncomingMessageAlert
    ): String {
        val cleanApp = alert.appLabel.trim().ifBlank { "ऐप" }
        val cleanSender = alert.sender.trim().ifBlank { "किसी" }
        return if (alert.sensitive) {
            "जान $ownerHindi, $cleanApp पर $cleanSender का ${alert.riskLabelHindi} मैसेज आया है। सुरक्षा के लिए मैंने पूरा नंबर या टेक्स्ट नहीं पढ़ा।"
        } else {
            val body = alert.text.trim().take(140)
            if (body.isNotEmpty() && alert.mediaTypeLabel == "text") {
                "$ownerHindi, ये मैसेज आया है $cleanApp पर $cleanSender का, ले सुन लो: $body"
            } else {
                "$ownerHindi, $cleanApp पर $cleanSender ने ${alert.mediaTypeLabel} भेजा है, ले सुन लो।"
            }
        }
    }

    fun formatLivePrompt(ownerHindi: String, alert: IncomingMessageAlert): String {
        val spoken = formatSpokenAnnouncement(ownerHindi, alert)
        return if (alert.sensitive) {
            "Incoming sensitive message alert right now. Say briefly in Hindi: \"$spoken\" Ask if they want to check it themselves. Do NOT auto-reply or read any OTP/password/bank digits."
        } else if (alert.canQuickReply) {
            "Incoming message arrived right now from ${alert.sender} on ${alert.appLabel}. Speak clearly in Hindi: \"$spoken\" Then ask briefly: \"जवाब भेजना है?\" If the user dictates a reply, call reply_to_notification(sender='${alert.sender}', app='${alert.appLabel.lowercase()}', reply_text=exact_words)."
        } else {
            "Incoming message arrived right now from ${alert.sender} on ${alert.appLabel}. Speak clearly in Hindi: \"$spoken\""
        }
    }
}
