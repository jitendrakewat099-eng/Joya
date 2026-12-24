package com.Lia.assistant.voice

import java.util.Locale

/**
 * Prevents duplicate outgoing sends for the same (app, recipient, message) within a
 * bounded cooldown window so Joya sends each requested message once, not repeatedly.
 */
class SingleSendGuard(
    private val cooldownMs: Long = DEFAULT_COOLDOWN_MS,
    private val maxEntries: Int = DEFAULT_MAX_ENTRIES
) {
    private val lock = Any()
    private val recentSends = object : LinkedHashMap<String, Long>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean =
            size > maxEntries
    }

    /**
     * Returns true and records the send key if this exact message was not already sent
     * within [cooldownMs]. Returns false if it is a duplicate inside the cooldown window.
     */
    fun tryAcquireSend(
        app: String,
        recipient: String,
        message: String,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        val key = buildKey(app, recipient, message)
        if (key.isEmpty()) return true
        synchronized(lock) {
            pruneExpiredLocked(nowMs)
            val previous = recentSends[key]
            if (previous != null && (nowMs - previous) < cooldownMs) {
                return false
            }
            recentSends[key] = nowMs
            return true
        }
    }

    /**
     * Releases a previously acquired send key when the actual OS dispatch failed before sending,
     * allowing the user to retry cleanly while still blocking duplicate sends after success.
     */
    fun releaseSend(app: String, recipient: String, message: String) {
        val key = buildKey(app, recipient, message)
        if (key.isEmpty()) return
        synchronized(lock) {
            recentSends.remove(key)
        }
    }

    fun clear() {
        synchronized(lock) {
            recentSends.clear()
        }
    }

    internal fun trackedSize(): Int = synchronized(lock) { recentSends.size }

    private fun pruneExpiredLocked(nowMs: Long) {
        val iter = recentSends.entries.iterator()
        while (iter.hasNext()) {
            val entry = iter.next()
            if ((nowMs - entry.value) >= cooldownMs) {
                iter.remove()
            }
        }
    }

    private fun buildKey(app: String, recipient: String, message: String): String {
        val normApp = normalize(app)
        val normRecipient = normalize(recipient)
        val normMessage = normalize(message)
        if (normMessage.isEmpty()) return ""
        return "$normApp|$normRecipient|$normMessage"
    }

    private fun normalize(raw: String): String =
        raw.trim().lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")

    companion object {
        const val DEFAULT_COOLDOWN_MS = 90_000L
        const val DEFAULT_MAX_ENTRIES = 120

        val shared = SingleSendGuard()
    }
}
