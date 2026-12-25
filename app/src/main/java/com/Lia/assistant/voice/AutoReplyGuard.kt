package com.Lia.assistant.voice

import java.util.Locale

/**
 * Ensures at most ONE fixed auto-reply is sent per incoming WhatsApp message
 * when Away Mode + Auto-Reply are both enabled.
 */
object AutoReplyGuard {
    const val DEFAULT_FIXED_REPLY = "जितेंद्र जी अभी बिज़ी हैं, उनसे बाद में बात कर लेना।"
    const val FIVE_MIN_WINDOW_MS = 5 * 60_000L
    private const val MAX_ENTRIES = 160
    private const val COOLDOWN_MS = 10 * 60_000L

    private val lock = Any()
    private val repliedMessages = object : LinkedHashMap<String, Long>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean =
            size > MAX_ENTRIES
    }

    fun tryAcquire(
        sender: String,
        incomingText: String,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val key = "${normalize(sender)}|${normalize(incomingText)}"
        if (sender.isBlank() || incomingText.isBlank()) return false
        synchronized(lock) {
            val iter = repliedMessages.entries.iterator()
            while (iter.hasNext()) {
                if ((nowMs - iter.next().value) >= COOLDOWN_MS) iter.remove()
            }
            val prev = repliedMessages[key]
            if (prev != null && (nowMs - prev) < COOLDOWN_MS) {
                return false
            }
            repliedMessages[key] = nowMs
            return true
        }
    }

    fun clear() {
        synchronized(lock) { repliedMessages.clear() }
    }

    private fun normalize(raw: String): String =
        raw.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
}
