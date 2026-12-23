package com.Lia.assistant.data

import android.content.Context

object ApiKeyExpiryPolicy {
    const val DEFAULT_VALIDITY_DAYS = 3L
    const val DEFAULT_VALIDITY_MS = DEFAULT_VALIDITY_DAYS * 24L * 60L * 60L * 1000L

    fun computeExpiryMs(nowMs: Long, validityMs: Long = DEFAULT_VALIDITY_MS): Long =
        nowMs + validityMs

    fun isExpired(expiresAtMs: Long, nowMs: Long): Boolean =
        expiresAtMs > 0L && nowMs >= expiresAtMs

    fun remainingLabel(expiresAtMs: Long, nowMs: Long): String {
        val remMs = expiresAtMs - nowMs
        if (remMs <= 0L) return "Expired"
        val totalMinutes = ((remMs + 59_999L) / 60_000L).coerceAtLeast(1L)
        val days = totalMinutes / (24L * 60L)
        val hours = (totalMinutes % (24L * 60L)) / 60L
        val mins = totalMinutes % 60L
        return when {
            days > 0L && hours > 0L -> "${days}d ${hours}h left"
            days > 0L -> "${days}d left"
            hours > 0L && mins > 0L -> "${hours}h ${mins}m left"
            hours > 0L -> "${hours}h left"
            else -> "${mins}m left"
        }
    }
}

object ApiKeyStore {
    private const val PREFS_NAME = "nova_prefs"
    private const val KEY_GEMINI_API = "gemini_api_key"
    private const val KEY_GEMINI_API_EXPIRES_AT = "gemini_api_key_expires_at"

    fun getKey(context: Context): String {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val key = prefs.getString(KEY_GEMINI_API, "")?.trim().orEmpty()
        if (key.isEmpty()) return ""

        val now = System.currentTimeMillis()
        var expiresAt = prefs.getLong(KEY_GEMINI_API_EXPIRES_AT, 0L)
        if (expiresAt <= 0L) {
            expiresAt = ApiKeyExpiryPolicy.computeExpiryMs(now)
            prefs.edit().putLong(KEY_GEMINI_API_EXPIRES_AT, expiresAt).apply()
        }
        if (ApiKeyExpiryPolicy.isExpired(expiresAt, now)) {
            clearKey(context)
            return ""
        }
        return key
    }

    fun saveKey(context: Context, key: String, nowMs: Long = System.currentTimeMillis()) {
        val clean = key.trim()
        if (clean.isEmpty()) {
            clearKey(context)
            return
        }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val expiresAt = ApiKeyExpiryPolicy.computeExpiryMs(nowMs)
        prefs.edit()
            .putString(KEY_GEMINI_API, clean)
            .putLong(KEY_GEMINI_API_EXPIRES_AT, expiresAt)
            .apply()
    }

    fun hasKey(context: Context): Boolean = getKey(context).isNotBlank()

    fun getExpiresAtMs(context: Context): Long {
        if (getKey(context).isEmpty()) return 0L
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getLong(KEY_GEMINI_API_EXPIRES_AT, 0L)
    }

    fun getRemainingLabel(context: Context): String? {
        val expiresAt = getExpiresAtMs(context)
        if (expiresAt <= 0L) return null
        return ApiKeyExpiryPolicy.remainingLabel(expiresAt, System.currentTimeMillis())
    }

    fun clearKey(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .remove(KEY_GEMINI_API)
            .remove(KEY_GEMINI_API_EXPIRES_AT)
            .apply()
    }
}
