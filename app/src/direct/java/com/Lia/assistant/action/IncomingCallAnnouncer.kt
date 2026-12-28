package com.Lia.assistant.action

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.TelephonyManager
import androidx.core.content.ContextCompat

/**
 * Direct-edition incoming call monitor.
 * Announces caller name or last 4 digits during both live Voice Mode and 24/7 standby when
 * READ_PHONE_STATE is granted. Does NOT inject AI audio into the cellular call uplink
 * (restricted by Android OS without default-dialer InCallService).
 */
object IncomingCallAnnouncer {
    private const val UNKNOWN_CALLER = "अनजान नंबर"
    private const val DEBOUNCE_MS = 5_000L

    private var receiver: BroadcastReceiver? = null
    @Volatile
    private var activeCallback: ((callerLabel: String) -> Unit)? = null
    private var lastAnnouncedMs = 0L
    private var lastAnnouncedLabel = ""

    fun hasReadPhoneState(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
            PackageManager.PERMISSION_GRANTED

    fun hasAnswerPhoneCalls(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ANSWER_PHONE_CALLS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            false
        }

    fun hasPermissions(context: Context): Boolean =
        hasReadPhoneState(context) && (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || hasAnswerPhoneCalls(context))

    fun setCallback(onRinging: (callerLabel: String) -> Unit) {
        activeCallback = onRinging
    }

    /**
     * Pure debounce decision helper:
     * - Duplicate identical caller labels inside 5s are suppressed.
     * - A first empty/unknown broadcast does NOT swallow a second broadcast carrying a real caller number/name.
     */
    internal fun shouldAnnounce(
        nowMs: Long,
        newLabel: String,
        prevMs: Long,
        prevLabel: String,
        windowMs: Long = DEBOUNCE_MS
    ): Boolean {
        val elapsed = nowMs - prevMs
        if (prevMs <= 0L || elapsed >= windowMs) return true
        val prevWasUnknown = prevLabel.isBlank() || prevLabel == UNKNOWN_CALLER
        val newIsKnown = newLabel.isNotBlank() && newLabel != UNKNOWN_CALLER
        if (prevWasUnknown && newIsKnown) return true
        return !newLabel.equals(prevLabel, ignoreCase = true)
    }

    fun start(context: Context, onRinging: (callerLabel: String) -> Unit) {
        val ctx = context.applicationContext
        activeCallback = onRinging
        if (receiver != null) return
        if (!hasReadPhoneState(ctx)) {
            return
        }
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                if (intent?.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
                val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
                if (state != TelephonyManager.EXTRA_STATE_RINGING) return

                @Suppress("DEPRECATION")
                val rawNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER).orEmpty()
                val label = resolveCallerLabel(ctx, rawNumber)
                val now = System.currentTimeMillis()
                if (!shouldAnnounce(now, label, lastAnnouncedMs, lastAnnouncedLabel)) return
                lastAnnouncedMs = now
                lastAnnouncedLabel = label

                val isSaved = rawNumber.isNotBlank() &&
                    ContactResolver.lookup(ctx, rawNumber) is ContactResolver.LookupResult.Found
                val norm = com.Lia.assistant.core.BlockedCallersStore.normalizeNumber(rawNumber)
                val isFav = norm.isNotEmpty() && com.Lia.assistant.core.FrequentCallersStore.getFavorites(ctx)
                    .any { com.Lia.assistant.core.BlockedCallersStore.normalizeNumber(it.number) == norm }

                val alreadyBlocked = rawNumber.isNotBlank() &&
                    com.Lia.assistant.core.BlockedCallersStore.isBlocked(ctx, rawNumber)
                val autoBlocked = !alreadyBlocked &&
                    rawNumber.isNotBlank() &&
                    com.Lia.assistant.core.BlockedCallersStore.recordIncomingRingAndShouldAutoBlock(
                        number = rawNumber,
                        isSavedContact = isSaved,
                        isFavorite = isFav
                    )
                if (autoBlocked) {
                    com.Lia.assistant.core.BlockedCallersStore.block(
                        ctx,
                        rawNumber,
                        label,
                        reason = "repeat_unknown_caller"
                    )
                }

                if (alreadyBlocked || autoBlocked) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && hasAnswerPhoneCalls(ctx)) {
                        runCatching { ctx.getSystemService(android.telecom.TelecomManager::class.java)?.endCall() }
                    }
                    activeCallback?.invoke("ब्लॉक किया गया नंबर: $label")
                    return
                }
                val autoAnswerEnabled = com.Lia.assistant.data.NovaPreferences.getBoolean(
                    ctx,
                    com.Lia.assistant.data.NovaPreferences.Keys.AUTO_ANSWER_CALLS_ENABLED,
                    false
                )
                if (autoAnswerEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && hasAnswerPhoneCalls(ctx)) {
                    val answered = runCatching {
                        val telecom = ctx.getSystemService(android.telecom.TelecomManager::class.java)
                            ?: return@runCatching false
                        telecom.acceptRingingCall()
                        val audioMgr = ctx.getSystemService(android.media.AudioManager::class.java)
                        @Suppress("DEPRECATION")
                        audioMgr?.isSpeakerphoneOn = true
                        true
                    }.getOrDefault(false)
                    if (answered) {
                        activeCallback?.invoke("$label (कॉल खुद उठा ली है, स्पीकर चालू)")
                        return
                    }
                }
                activeCallback?.invoke(label)
            }
        }
        val filter = IntentFilter(TelephonyManager.ACTION_PHONE_STATE_CHANGED)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ctx.registerReceiver(r, filter, Context.RECEIVER_EXPORTED)
            } else {
                ctx.registerReceiver(r, filter)
            }
            receiver = r
        }
    }

    fun stop(context: Context) {
        activeCallback = null
        val r = receiver ?: return
        receiver = null
        runCatching { context.applicationContext.unregisterReceiver(r) }
    }

    private fun resolveCallerLabel(ctx: Context, rawNumber: String): String {
        val clean = rawNumber.trim()
        if (clean.isEmpty()) return UNKNOWN_CALLER
        val lookup = ContactResolver.lookup(ctx, clean)
        if (lookup is ContactResolver.LookupResult.Found) {
            return lookup.name
        }
        val digits = clean.filter { it.isDigit() }
        return if (digits.length >= 4) {
            "$UNKNOWN_CALLER (आखिरी 4 अंक ${digits.takeLast(4)})"
        } else {
            UNKNOWN_CALLER
        }
    }
}
