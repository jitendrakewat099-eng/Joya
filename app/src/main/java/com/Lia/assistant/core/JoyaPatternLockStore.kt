package com.Lia.assistant.core

import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.Lia.assistant.data.NovaPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * Local 3x3 Pattern Lock & optional voice-passphrase unlock for Joya itself.
 *
 * Security & OS honesty:
 * - Stores only a salted SHA-256 hash (never plaintext pattern digits).
 * - Android strictly forbids third-party apps from unlocking or bypassing the device's
 *   system OS lock screen PIN/Pattern. Use [openPhoneSecuritySettings] for OS lock setup.
 */
object JoyaPatternLockStore {
    const val MIN_NODES = 4
    const val DEFAULT_VOICE_PHRASE = "जोया लॉक खोलो"

    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _isEnabled = MutableStateFlow(false)
    val isEnabled: StateFlow<Boolean> = _isEnabled.asStateFlow()

    private val _hasPattern = MutableStateFlow(false)
    val hasPattern: StateFlow<Boolean> = _hasPattern.asStateFlow()

    fun init(context: Context) {
        val ctx = context.applicationContext
        val hash = NovaPreferences.getString(ctx, NovaPreferences.Keys.JOYA_PATTERN_HASH, "")
        val enabled = NovaPreferences.getBoolean(ctx, NovaPreferences.Keys.JOYA_PATTERN_ENABLED, false) && hash.isNotBlank()
        _hasPattern.value = hash.isNotBlank()
        _isEnabled.value = enabled
        _isLocked.value = enabled
    }

    fun encodeNodes(nodes: List<Int>): String =
        nodes.distinct().filter { it in 0..8 }.joinToString("-")

    fun sha256Hex(input: String, salt: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        val bytes = md.digest("$salt:$input".toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun isValidPattern(nodes: List<Int>): Boolean =
        nodes.distinct().count { it in 0..8 } >= MIN_NODES

    fun savePattern(context: Context, nodes: List<Int>): Boolean {
        if (!isValidPattern(nodes)) return false
        val ctx = context.applicationContext
        val saltBytes = ByteArray(16)
        SecureRandom().nextBytes(saltBytes)
        val salt = Base64.getEncoder().withoutPadding().encodeToString(saltBytes)
        val hash = sha256Hex(encodeNodes(nodes), salt)
        NovaPreferences.putString(ctx, NovaPreferences.Keys.JOYA_PATTERN_SALT, salt)
        NovaPreferences.putString(ctx, NovaPreferences.Keys.JOYA_PATTERN_HASH, hash)
        NovaPreferences.putBoolean(ctx, NovaPreferences.Keys.JOYA_PATTERN_ENABLED, true)
        _hasPattern.value = true
        _isEnabled.value = true
        _isLocked.value = false
        return true
    }

    fun verifyPattern(context: Context, nodes: List<Int>): Boolean {
        if (!isValidPattern(nodes)) return false
        val ctx = context.applicationContext
        val salt = NovaPreferences.getString(ctx, NovaPreferences.Keys.JOYA_PATTERN_SALT, "")
        val savedHash = NovaPreferences.getString(ctx, NovaPreferences.Keys.JOYA_PATTERN_HASH, "")
        if (salt.isBlank() || savedHash.isBlank()) return false
        val candidate = sha256Hex(encodeNodes(nodes), salt)
        val ok = MessageDigest.isEqual(
            candidate.toByteArray(Charsets.UTF_8),
            savedHash.toByteArray(Charsets.UTF_8)
        )
        if (ok) _isLocked.value = false
        return ok
    }

    fun setEnabled(context: Context, enabled: Boolean): Boolean {
        val ctx = context.applicationContext
        val hasHash = NovaPreferences.getString(ctx, NovaPreferences.Keys.JOYA_PATTERN_HASH, "").isNotBlank()
        val finalEnabled = enabled && hasHash
        NovaPreferences.putBoolean(ctx, NovaPreferences.Keys.JOYA_PATTERN_ENABLED, finalEnabled)
        _hasPattern.value = hasHash
        _isEnabled.value = finalEnabled
        if (!finalEnabled) _isLocked.value = false
        return finalEnabled
    }

    fun clearPattern(context: Context) {
        val ctx = context.applicationContext
        NovaPreferences.putString(ctx, NovaPreferences.Keys.JOYA_PATTERN_HASH, "")
        NovaPreferences.putString(ctx, NovaPreferences.Keys.JOYA_PATTERN_SALT, "")
        NovaPreferences.putBoolean(ctx, NovaPreferences.Keys.JOYA_PATTERN_ENABLED, false)
        _hasPattern.value = false
        _isEnabled.value = false
        _isLocked.value = false
    }

    fun lockNow(context: Context): Boolean {
        val hasHash = NovaPreferences.getString(context, NovaPreferences.Keys.JOYA_PATTERN_HASH, "").isNotBlank()
        if (!hasHash) return false
        NovaPreferences.putBoolean(context, NovaPreferences.Keys.JOYA_PATTERN_ENABLED, true)
        _hasPattern.value = true
        _isEnabled.value = true
        _isLocked.value = true
        return true
    }

    fun getVoicePhrase(context: Context): String =
        NovaPreferences.getString(context, NovaPreferences.Keys.JOYA_VOICE_UNLOCK_PHRASE, DEFAULT_VOICE_PHRASE)
            .ifBlank { DEFAULT_VOICE_PHRASE }

    fun saveVoicePhrase(context: Context, phrase: String) {
        val clean = phrase.trim().ifBlank { DEFAULT_VOICE_PHRASE }.take(40)
        NovaPreferences.putString(context, NovaPreferences.Keys.JOYA_VOICE_UNLOCK_PHRASE, clean)
    }

    fun matchesVoicePhrase(spoken: String, configuredPhrase: String): Boolean {
        val normSpoken = spoken.lowercase().replace(Regex("[,!.?।\"'`]+"), " ").replace(Regex("\\s+"), " ").trim()
        val normTarget = configuredPhrase.lowercase().replace(Regex("[,!.?।\"'`]+"), " ").replace(Regex("\\s+"), " ").trim()
        if (normSpoken.isEmpty() || normTarget.isEmpty()) return false
        if (normSpoken.contains(normTarget)) return true
        val normDefault = DEFAULT_VOICE_PHRASE.lowercase().replace(Regex("\\s+"), " ").trim()
        return normTarget == normDefault && (
            normSpoken.contains("लॉक खोलो") ||
                normSpoken.contains("पैटर्न खोलो") ||
                normSpoken.contains("unlock joya") ||
                normSpoken.contains("open lock")
            )
    }

    fun unlockWithVoice(context: Context, spoken: String): Boolean {
        if (!_isEnabled.value && !_hasPattern.value) return false
        val ok = matchesVoicePhrase(spoken, getVoicePhrase(context))
        if (ok) _isLocked.value = false
        return ok
    }

    fun openPhoneSecuritySettings(context: Context): Boolean = runCatching {
        val intent = Intent(Settings.ACTION_SECURITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.applicationContext.startActivity(intent)
        true
    }.getOrDefault(false)
}
