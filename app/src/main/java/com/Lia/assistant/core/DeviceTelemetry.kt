package com.Lia.assistant.core

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import com.Lia.assistant.voice.NetworkResilience
import java.util.Locale

data class DeviceTelemetrySnapshot(
    val ramUsedMb: Long,
    val ramTotalMb: Long,
    val ramPercent: Float,
    val storageUsedGb: Float,
    val storageTotalGb: Float,
    val storagePercent: Float,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val batteryTempC: Float,
    val signalBars: Int,
    val networkLabel: String,
    val uptimeLabel: String
)

object DeviceTelemetry {
    fun capture(context: Context): DeviceTelemetrySnapshot {
        val appCtx = context.applicationContext

        // RAM
        val am = appCtx.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalRamMb = (memInfo.totalMem / (1024L * 1024L)).coerceAtLeast(1L)
        val availRamMb = (memInfo.availMem / (1024L * 1024L)).coerceIn(0L, totalRamMb)
        val usedRamMb = (totalRamMb - availRamMb).coerceAtLeast(0L)
        val ramPct = computeFraction(usedRamMb.toDouble(), totalRamMb.toDouble())

        // Storage
        val stat = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
        val totalBytes = stat?.totalBytes?.coerceAtLeast(1L) ?: 1L
        val availBytes = stat?.availableBytes?.coerceIn(0L, totalBytes) ?: 0L
        val usedBytes = (totalBytes - availBytes).coerceAtLeast(0L)
        val totalStorageGb = (totalBytes / 1_073_741_824.0).toFloat()
        val usedStorageGb = (usedBytes / 1_073_741_824.0).toFloat()
        val storagePct = computeFraction(usedBytes.toDouble(), totalBytes.toDouble())

        // Battery
        val batteryIntent = runCatching {
            appCtx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.coerceAtLeast(1) ?: 100
        val batteryPct = if (level >= 0) ((level * 100) / scale).coerceIn(0, 100) else 0
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val batteryTempC = (tempTenths / 10f).coerceAtLeast(0f)

        // Network
        val bars = NetworkResilience.signalBars(appCtx)
        val networkLabel = detectTransportLabel(appCtx)

        return DeviceTelemetrySnapshot(
            ramUsedMb = usedRamMb,
            ramTotalMb = totalRamMb,
            ramPercent = ramPct,
            storageUsedGb = usedStorageGb,
            storageTotalGb = totalStorageGb,
            storagePercent = storagePct,
            batteryPercent = batteryPct,
            isCharging = isCharging,
            batteryTempC = batteryTempC,
            signalBars = bars,
            networkLabel = networkLabel,
            uptimeLabel = formatUptime(SystemClock.elapsedRealtime())
        )
    }

    internal fun computeFraction(used: Double, total: Double): Float {
        if (total <= 0.0) return 0f
        return (used / total).toFloat().coerceIn(0f, 1f)
    }

    fun formatUptime(elapsedMs: Long): String {
        val totalMin = (elapsedMs / 60_000L).coerceAtLeast(0L)
        val days = totalMin / (24L * 60L)
        val hours = (totalMin % (24L * 60L)) / 60L
        val mins = totalMin % 60L
        return when {
            days > 0L -> "${days}d ${hours}h"
            hours > 0L -> "${hours}h ${mins}m"
            else -> "${mins}m"
        }
    }

    fun formatGb(value: Float): String = String.format(Locale.US, "%.1f GB", value)

    private fun detectTransportLabel(context: Context): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return "Unknown"
        val network = cm.activeNetwork ?: return "Offline"
        val caps = cm.getNetworkCapabilities(network) ?: return "Offline"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Online"
        }
    }
}
