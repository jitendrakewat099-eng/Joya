package com.Lia.assistant.voice

import java.util.Locale

enum class IncomingMediaType(val labelHindi: String) {
    TEXT("text"),
    PHOTO("फोटो"),
    VIDEO("वीडियो"),
    VOICE_NOTE("वॉइस नोट"),
    AUDIO("ऑडियो"),
    DOCUMENT("फ़ाइल")
}

/**
 * Pure-Kotlin classifier for incoming message notifications across WhatsApp, Instagram,
 * Messenger, Telegram, and SMS. Detects media type, maps package names, and flags
 * sensitive financial / credential / OTP content so replies always require user confirmation.
 */
object IncomingMessageClassifier {
    fun appLabelForPackage(packageName: String): String? = when (packageName.lowercase(Locale.ROOT)) {
        "com.whatsapp", "com.whatsapp.w4b" -> "WhatsApp"
        "com.instagram.android" -> "Instagram"
        "com.facebook.orca" -> "Messenger"
        "org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram" -> "Telegram"
        "com.google.android.apps.messaging", "com.android.mms", "com.samsung.android.messaging" -> "SMS"
        else -> null
    }

    fun detectMediaType(rawText: String): IncomingMediaType {
        val text = rawText.trim().lowercase(Locale.ROOT)
        return when {
            text.contains("voice message") || text.contains("voice note") ||
                text.contains("वॉइस मैसेज") || text.contains("वॉइस नोट") ||
                text.contains("🎤") -> IncomingMediaType.VOICE_NOTE
            text.contains("photo") || text.contains("image") || text.contains("फ़ोटो") ||
                text.contains("फोटो") || text.contains("तस्वीर") || text.contains("📷") -> IncomingMediaType.PHOTO
            text.contains("video") || text.contains("वीडियो") || text.contains("🎥") -> IncomingMediaType.VIDEO
            text.contains("audio") || text.contains("ऑडियो") || text.contains("🎵") -> IncomingMediaType.AUDIO
            text.contains("document") || text.contains("pdf") || text.contains("फ़ाइल") ||
                text.contains("फाइल") || text.contains("📄") -> IncomingMediaType.DOCUMENT
            else -> IncomingMediaType.TEXT
        }
    }

    fun isSensitiveMessage(rawText: String): Boolean {
        val text = rawText.trim().lowercase(Locale.ROOT)
        if (text.isEmpty()) return false
        val keywords = listOf(
            "otp", "one time password", "ओटीपी",
            "password", "passcode", "pin", "पासवर्ड", "पिन",
            "bank", "account", "ifsc", "upi", "gpay", "phonepe", "paytm", "cvv", "card number",
            "बैंक", "खाता", "यूपीआई", "कार्ड",
            "rs.", "rs ", "inr", "₹", "rupees", "paise", "money", "payment", "transfer", "loan", "refund",
            "पैसे", "रुपये", "रुपए", "पेमेंट", "ट्रांसफर", "उधार", "लोन",
            "aadhaar", "aadhar", "pan card", "आधार", "पैन"
        )
        return keywords.any { text.contains(it) }
    }
}
