package com.Lia.assistant.core

import java.util.Locale

enum class OfflineIntent {
    TIME_IST,
    BATTERY,
    STORAGE,
    TORCH_ON,
    TORCH_OFF,
    REQUIRES_INTERNET,
    NONE
}

/**
 * Instant, zero-network local intent detector so Joya answers critical queries
 * (IST time, battery, storage, torch) in milliseconds even when offline or on 1-bar signal.
 */
object OfflineCommandRouter {
    fun classify(rawText: String): OfflineIntent {
        val t = rawText.trim().lowercase(Locale.ROOT)
        if (t.isEmpty()) return OfflineIntent.NONE

        return when {
            listOf("कितना बजा", "kitna baja", "samay", "समय", "time", "tarikh", "तारीख", "date").any { t.contains(it) } ->
                OfflineIntent.TIME_IST

            listOf("बैटरी", "battery", "charge kitna", "चार्ज कितना").any { t.contains(it) } ->
                OfflineIntent.BATTERY

            listOf("स्टोरेज", "storage", "memory kitni", "जगह कितनी").any { t.contains(it) } ->
                OfflineIntent.STORAGE

            listOf("टॉर्च बंद", "torch off", "flashlight off", "flash off").any { t.contains(it) } ->
                OfflineIntent.TORCH_OFF

            listOf("टॉर्च चालू", "टॉर्च जला", "torch on", "flashlight on", "flash on").any { t.contains(it) } ->
                OfflineIntent.TORCH_ON

            listOf("whatsapp", "व्हाट्सएप", "instagram", "इंस्टाग्राम", "youtube", "यूट्यूब", "download", "डाउनलोड", "google", "गूगल").any { t.contains(it) } ->
                OfflineIntent.REQUIRES_INTERNET

            else -> OfflineIntent.NONE
        }
    }

    const val OFFLINE_INTERNET_REQUIRED_HINDI =
        "अभी इंटरनेट बंद है। यह काम इंटरनेट आने पर ही होगा — समय, अलार्म, बैटरी, स्टोरेज, टॉर्च और सामान्य कॉल अभी भी चल रहे हैं।"
}
