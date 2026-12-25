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
 * Announces caller name or last 4 digits during an active Voice Mode session when READ_PHONE_STATE is granted.
 * Does NOT inject AI audio into the cellular call uplink (restricted by Android OS without default-dialer InCallService).
 */
object IncomingCallAnnouncer {
    private var receiver: BroadcastReceiver? = null
    private var lastAnnouncedMs = 0L

    fun start(context: Context, onRinging: (callerLabel: String) -> Unit) {
        val ctx = context.applicationContext
        if (receiver != null) return
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_PHONE_STATE) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val r = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                if (intent?.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
                val state = intent.getStringExtra(TelephonyManager.EXTRA_STATE) ?: return
                if (state != TelephonyManager.EXTRA_STATE_RINGING) return
                val now = System.currentTimeMillis()
                if (now - lastAnnouncedMs < 5_000L) return
                lastAnnouncedMs = now

                @Suppress("DEPRECATION")
                val rawNumber = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER).orEmpty()
                val label = resolveCallerLabel(ctx, rawNumber)
                val isSaved = rawNumber.isNotBlank() &&
                    ContactResolver.lookup(ctx, rawNumber) is ContactResolver.LookupResult.Found
                val norm = com.Lia.assistant.core.BlockedCallersStore.normalizeNumber(rawNumber)
                val isFav = norm.isNotEmpty() && com.Lia.assistant.core.FrequentCallersStore.getFavorites(ctx)
                    .any { com.Lia.assistant.core.BlockedCallersStore.normalizeNumber(it.number) == norm }

                val alreadyBlocked = com.Lia.assistant.core.BlockedCallersStore.isBlocked(ctx, rawNumber)
                val autoBlocked = !alreadyBlocked &&
                    com.Lia.assistant.core.BlockedCallersStore.recordIncomingRingAndShouldAutoBlock(
                        number = rawNumber,
                        isSavedContact = isSaved,
                        isFavorite = isFav
                    )
                if (autoBlocked && rawNumber.isNotBlank()) {
                    com.Lia.assistant.core.BlockedCallersStore.block(ctx, rawNumber, label, reason = "repeat_unknown_caller")
                }

                if (alreadyBlocked || autoBlocked) {
                    val hasAnswerPerm = ContextCompat.checkSelfPermission(
                        ctx,
                        Manifest.permission.ANSWER_PHONE_CALLS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && hasAnswerPerm) {
                        runCatching { ctx.getSystemService(android.telecom.TelecomManager::class.java)?.endCall() }
                    }
                    onRinging("ब्लॉक किया गया नंबर: $label")
                    return
                }
                onRinging(label)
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
        val r = receiver ?: return
        receiver = null
        runCatching { context.applicationContext.unregisterReceiver(r) }
    }

    private fun resolveCallerLabel(ctx: Context, rawNumber: String): String {
        val clean = rawNumber.trim()
        if (clean.isEmpty()) return "अनजान नंबर"
        val lookup = ContactResolver.lookup(ctx, clean)
        if (lookup is ContactResolver.LookupResult.Found) {
            return lookup.name
        }
        val digits = clean.filter { it.isDigit() }
        return if (digits.length >= 4) {
            "अनजान नंबर (आखिरी 4 अंक ${digits.takeLast(4)})"
        } else {
            "अनजान नंबर"
        }
    }
}
