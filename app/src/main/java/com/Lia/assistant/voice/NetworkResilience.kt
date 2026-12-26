package com.Lia.assistant.voice

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlin.math.min

/**
 * Weak-network helpers: connectivity check and capped exponential backoff.
 */
object NetworkResilience {
    const val BASE_BACKOFF_MS = 1_200L
    const val MAX_BACKOFF_MS = 15_000L

    fun exponentialBackoffMs(
        attempt: Int,
        baseMs: Long = BASE_BACKOFF_MS,
        maxMs: Long = MAX_BACKOFF_MS
    ): Long {
        val safeAttempt = attempt.coerceAtLeast(1).coerceAtMost(10)
        val multiplier = 1L shl (safeAttempt - 1)
        return min(maxMs, baseMs * multiplier)
    }

    /**
     * Determines whether low-bandwidth voice protection should be active.
     * mode: "AUTO" (active on 0..2 bars), "ON" (forced on), or "OFF" (forced off).
     */
    fun shouldEnableLowBandwidth(mode: String, signalBars: Int): Boolean = when (mode.uppercase()) {
        "ON" -> true
        "OFF" -> false
        else -> signalBars in 0..2
    }

    fun stalledConnectMs(lowBandwidth: Boolean): Long = if (lowBandwidth) 14_000L else 6_000L
    fun thinkingTimeoutMs(lowBandwidth: Boolean): Long = if (lowBandwidth) 12_000L else 5_000L
    fun toolTimeoutMs(lowBandwidth: Boolean): Long = if (lowBandwidth) 10_000L else 5_000L
    fun maxSendFailures(lowBandwidth: Boolean): Int = if (lowBandwidth) 5 else 2

    fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    /**
     * Converts RSSI dBm (Wi-Fi/cellular) into 0..4 signal bars.
     */
    fun dbmToBars(dbm: Int): Int = when {
        dbm == Int.MIN_VALUE || dbm <= -115 -> 0
        dbm >= -60 -> 4
        dbm >= -75 -> 3
        dbm >= -90 -> 2
        dbm >= -105 -> 1
        else -> 0
    }

    fun signalBars(context: Context): Int {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return 0
        val active = cm.activeNetwork ?: return 0
        val caps = cm.getNetworkCapabilities(active) ?: return 0
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return 0
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            val strength = caps.signalStrength
            if (strength != NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED) {
                return dbmToBars(strength)
            }
        }
        return if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) 3 else 1
    }

    fun networkTypeLabel(context: Context): String {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return "Offline"
        val active = cm.activeNetwork ?: return "Offline"
        val caps = cm.getNetworkCapabilities(active) ?: return "Offline"
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return "Offline"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile Data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Other"
        }
    }
}
