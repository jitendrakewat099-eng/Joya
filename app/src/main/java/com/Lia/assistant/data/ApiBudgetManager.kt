package com.Lia.assistant.data

import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Pure-Kotlin 4–5 day API budget helpers:
 * - Exact + lightweight token-overlap semantic response cache.
 * - Multi-key pool rotation with per-key cooldowns on HTTP 429 / 5xx errors.
 * - Conversation context compression to keep token usage lean on slow networks.
 */
object ApiBudgetManager {
    private const val CACHE_TTL_MS = 6L * 60L * 60L * 1000L // 6 hours
    private const val MAX_CACHE_ENTRIES = 48
    private const val SEMANTIC_MATCH_THRESHOLD = 0.85

    private const val COOLDOWN_429_MS = 60_000L
    private const val COOLDOWN_5XX_MS = 20_000L

    private data class CacheEntry(
        val normalizedKey: String,
        val tokens: Set<String>,
        val reply: String,
        val model: String,
        val savedAtMs: Long
    )

    private val responseCache = ConcurrentHashMap<String, CacheEntry>()
    private val keyCooldownUntil = ConcurrentHashMap<String, Long>()

    fun normalizeQuery(text: String): String = text.trim()
        .lowercase(Locale.ROOT)
        .replace(Regex("[?.,!।\"'():;]+"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    fun tokenize(text: String): Set<String> = normalizeQuery(text)
        .split(' ')
        .filter { it.length >= 2 }
        .toSet()

    fun jaccardSimilarity(a: Set<String>, b: Set<String>): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val intersection = a.intersect(b).size.toDouble()
        val union = a.union(b).size.toDouble()
        return if (union == 0.0) 0.0 else intersection / union
    }

    fun getCachedReply(prompt: String, nowMs: Long = System.currentTimeMillis()): Pair<String, String>? {
        val norm = normalizeQuery(prompt)
        if (norm.length < 3) return null

        responseCache[norm]?.let { exact ->
            if (nowMs - exact.savedAtMs < CACHE_TTL_MS) {
                return exact.reply to "${exact.model} (cached)"
            } else {
                responseCache.remove(norm)
            }
        }

        val queryTokens = tokenize(norm)
        if (queryTokens.size < 3) return null
        var bestEntry: CacheEntry? = null
        var bestScore = SEMANTIC_MATCH_THRESHOLD
        for (entry in responseCache.values) {
            if (nowMs - entry.savedAtMs >= CACHE_TTL_MS) continue
            val score = jaccardSimilarity(queryTokens, entry.tokens)
            if (score >= bestScore) {
                bestScore = score
                bestEntry = entry
            }
        }
        return bestEntry?.let { it.reply to "${it.model} (cached)" }
    }

    fun putCachedReply(
        prompt: String,
        reply: String,
        model: String,
        nowMs: Long = System.currentTimeMillis()
    ) {
        val norm = normalizeQuery(prompt)
        val cleanReply = reply.trim()
        if (norm.length < 3 || cleanReply.isEmpty()) return
        if (responseCache.size >= MAX_CACHE_ENTRIES) {
            val oldest = responseCache.entries.minByOrNull { it.value.savedAtMs }?.key
            if (oldest != null) responseCache.remove(oldest)
        }
        responseCache[norm] = CacheEntry(
            normalizedKey = norm,
            tokens = tokenize(norm),
            reply = cleanReply,
            model = model,
            savedAtMs = nowMs
        )
    }

    fun parseKeyPool(rawKeys: String): List<String> = rawKeys
        .split(',', '\n', ';')
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()

    fun markKeyError(apiKey: String, httpCode: Int, nowMs: Long = System.currentTimeMillis()) {
        val clean = apiKey.trim()
        if (clean.isEmpty()) return
        val cooldown = when {
            httpCode == 429 -> COOLDOWN_429_MS
            httpCode in 500..599 -> COOLDOWN_5XX_MS
            else -> return
        }
        keyCooldownUntil[clean] = nowMs + cooldown
    }

    fun selectHealthyKeys(rawKeys: String, nowMs: Long = System.currentTimeMillis()): List<String> {
        val pool = parseKeyPool(rawKeys)
        if (pool.isEmpty()) return emptyList()
        val healthy = pool.filter { key ->
            val until = keyCooldownUntil[key] ?: 0L
            nowMs >= until
        }
        return if (healthy.isNotEmpty()) healthy else pool
    }

    fun compressContextChars(text: String, maxChars: Int = 1400): String {
        val clean = text.trim()
        return if (clean.length <= maxChars) clean else clean.takeLast(maxChars)
    }

    fun clearAllForTesting() {
        responseCache.clear()
        keyCooldownUntil.clear()
    }
}
