package com.Lia.assistant.action

import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.app.NotificationManager
import androidx.core.net.toUri
import org.json.JSONObject
import java.util.Locale

/**
 * Shared, real Android device status and settings control helper used by both flavors.
 * Direct flavor may layer Accessibility taps on top for OS-restricted toggles; Play flavor
 * opens the official Settings panels/screens without Accessibility.
 */
object DeviceControlHelper {

    @Volatile
    private var lastTorchState: Boolean? = null

    fun normalizeSettingKey(raw: String): String {
        val k = raw.trim().lowercase(Locale.ROOT)
        return when {
            k.contains("wifi") || k.contains("wi-fi") || k.contains("वाई") -> "wifi"
            k.contains("bluetooth") || k.contains("bt") || k.contains("ब्लूटूथ") -> "bluetooth"
            k.contains("location") || k.contains("gps") || k.contains("लोकेशन") -> "location"
            k.contains("brightness") || k.contains("ब्राइटनेस") -> "brightness"
            k.contains("airplane") || k.contains("flight") || k.contains("एयरप्लेन") || k.contains("फ्लाइट") -> "airplane_mode"
            k.contains("rotate") || k.contains("rotation") || k.contains("रोटेट") -> "auto_rotate"
            k.contains("torch") || k.contains("flash") || k.contains("टॉर्च") || k.contains("फ्लैश") -> "flashlight"
            k.contains("battery") || k.contains("power") || k.contains("बैटरी") -> "battery_saver"
            k.contains("dnd") || k.contains("disturb") || k.contains("शांत") -> "dnd"
            k.contains("ringer") || k.contains("silent") || k.contains("vibrate") || k.contains("रिंगर") -> "ringer_mode"
            k.contains("media") -> "media_volume"
            k.contains("alarm") || k.contains("अलार्म") -> "alarm_volume"
            k.contains("ring") && k.contains("vol") -> "ring_volume"
            k.contains("volume") || k.contains("sound") || k.contains("आवाज") || k.contains("वॉल्यूम") -> "volume"
            k.contains("data") || k.contains("internet") || k.contains("mobile") || k.contains("डेटा") -> "mobile_data"
            k.contains("hotspot") || k.contains("tether") || k.contains("हॉटस्पॉट") -> "hotspot"
            k.contains("display") || k.contains("screen") || k.contains("डिस्प्ले") -> "display"
            k.contains("notif") || k.contains("नोटिफिकेशन") -> "notifications"
            k.contains("accessib") -> "accessibility"
            k.contains("storage") || k.contains("स्टोरेज") -> "storage"
            k.contains("lang") || k.contains("भाषा") -> "language"
            k.contains("date") || k.contains("time") -> "date_time"
            k.contains("app") -> "apps"
            k.contains("privacy") -> "privacy"
            k.contains("security") || k.contains("lock") -> "security"
            k.contains("all") || k.contains("everything") || k.contains("सब") -> "all"
            else -> k.ifEmpty { "all" }
        }
    }

    fun isOsRestrictedToggle(settingKey: String): Boolean = settingKey in setOf(
        "wifi", "bluetooth", "location", "airplane_mode", "mobile_data", "hotspot", "battery_saver", "dnd"
    )

    fun getBatteryStatus(context: Context): JSONObject {
        val appCtx = context.applicationContext
        val sticky = runCatching {
            appCtx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()

        val level = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = sticky?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val bm = appCtx.getSystemService(BatteryManager::class.java)
        val percent = if (level >= 0 && scale > 0) {
            ((level * 100f) / scale.toFloat()).toInt().coerceIn(0, 100)
        } else {
            bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.takeIf { it in 0..100 } ?: -1
        }

        val statusInt = sticky?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val status = when (statusInt) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "charging"
            BatteryManager.BATTERY_STATUS_FULL -> "full"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "discharging"
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "not_charging"
            else -> "unknown"
        }
        val plugged = sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val chargeSource = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "ac"
            BatteryManager.BATTERY_PLUGGED_USB -> "usb"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "wireless"
            else -> "none"
        }
        val tempTenths = sticky?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val pm = appCtx.getSystemService(PowerManager::class.java)
        val batterySaver = pm?.isPowerSaveMode ?: false

        return JSONObject()
            .put("result", "ok")
            .put("percent", percent)
            .put("status", status)
            .put("is_charging", status == "charging" || status == "full" || plugged > 0)
            .put("charge_source", chargeSource)
            .put("battery_saver", batterySaver)
            .put("temperature_c", tempTenths / 10.0)
    }

    fun getSettingStatus(context: Context, rawSetting: String): JSONObject {
        val appCtx = context.applicationContext
        val key = normalizeSettingKey(rawSetting)
        if (key == "all") {
            return JSONObject()
                .put("result", "ok")
                .put("wifi", readWifiEnabled(appCtx))
                .put("wifi_connected", readWifiConnected(appCtx))
                .put("bluetooth", readBluetoothEnabled(appCtx))
                .put("location", readLocationEnabled(appCtx))
                .put("airplane_mode", readAirplaneMode(appCtx))
                .put("auto_rotate", readAutoRotate(appCtx))
                .put("brightness_percent", readBrightnessPercent(appCtx))
                .put("brightness_auto", readBrightnessAuto(appCtx))
                .put("ringer_mode", readRingerMode(appCtx))
                .put("media_volume_percent", readVolumePercent(appCtx, AudioManager.STREAM_MUSIC))
                .put("ring_volume_percent", readVolumePercent(appCtx, AudioManager.STREAM_RING))
                .put("battery_saver", readBatterySaver(appCtx))
                .put("dnd", readDndEnabled(appCtx))
                .put("flashlight", lastTorchState?.let { if (it) "on" else "off" } ?: "unknown")
        }

        val out = JSONObject().put("result", "ok").put("setting", key)
        when (key) {
            "wifi" -> {
                out.put("enabled", readWifiEnabled(appCtx))
                out.put("connected", readWifiConnected(appCtx))
            }
            "bluetooth" -> out.put("enabled", readBluetoothEnabled(appCtx))
            "location" -> out.put("enabled", readLocationEnabled(appCtx))
            "airplane_mode" -> out.put("enabled", readAirplaneMode(appCtx))
            "auto_rotate" -> out.put("enabled", readAutoRotate(appCtx))
            "brightness" -> {
                out.put("percent", readBrightnessPercent(appCtx))
                out.put("auto", readBrightnessAuto(appCtx))
            }
            "ringer_mode" -> out.put("mode", readRingerMode(appCtx))
            "volume", "media_volume" -> out.put("percent", readVolumePercent(appCtx, AudioManager.STREAM_MUSIC))
            "ring_volume" -> out.put("percent", readVolumePercent(appCtx, AudioManager.STREAM_RING))
            "alarm_volume" -> out.put("percent", readVolumePercent(appCtx, AudioManager.STREAM_ALARM))
            "battery_saver" -> out.put("enabled", readBatterySaver(appCtx))
            "dnd" -> out.put("enabled", readDndEnabled(appCtx))
            "flashlight" -> out.put("state", lastTorchState?.let { if (it) "on" else "off" } ?: "unknown")
            else -> {
                out.put("note", "Open this setting screen to inspect it directly.")
            }
        }
        return out
    }

    /**
     * Applies settings that Android allows directly (flashlight, volumes, ringer mode,
     * brightness/auto-rotate when WRITE_SETTINGS is granted) or opens the right Settings panel.
     */
    fun applyDirectOrOpenPanel(context: Context, rawSetting: String, rawValue: String): JSONObject {
        val appCtx = context.applicationContext
        val key = normalizeSettingKey(rawSetting)
        val value = rawValue.trim().lowercase(Locale.ROOT)
        if (value == "open" || value == "show" || value == "check" || value.isEmpty()) {
            return openSettingsScreen(appCtx, key)
        }

        return when (key) {
            "flashlight" -> toggleFlashlight(appCtx, value)
            "volume", "media_volume" -> adjustVolume(appCtx, AudioManager.STREAM_MUSIC, "media_volume", value)
            "ring_volume" -> adjustVolume(appCtx, AudioManager.STREAM_RING, "ring_volume", value)
            "alarm_volume" -> adjustVolume(appCtx, AudioManager.STREAM_ALARM, "alarm_volume", value)
            "ringer_mode" -> setRingerMode(appCtx, value)
            "brightness" -> setBrightness(appCtx, value)
            "auto_rotate" -> setAutoRotate(appCtx, value)
            else -> openSettingsScreen(appCtx, key)
                .put("requested_value", value)
                .put("direct_toggle_supported", false)
        }
    }

    fun openSettingsScreen(context: Context, rawSetting: String): JSONObject {
        val appCtx = context.applicationContext
        val key = normalizeSettingKey(rawSetting)
        val (primary, fallback) = settingsIntentsFor(key)
        val launched = startSafe(appCtx, primary) || (fallback != null && startSafe(appCtx, fallback))
        return JSONObject()
            .put("result", if (launched) "settings_opened" else "settings_unavailable")
            .put("setting", key)
    }

    private fun settingsIntentsFor(key: String): Pair<Intent, Intent?> {
        val primary = when (key) {
            "wifi" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Intent(Settings.Panel.ACTION_WIFI)
            } else Intent(Settings.ACTION_WIFI_SETTINGS)
            "mobile_data" -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
            } else Intent(Settings.ACTION_DATA_ROAMING_SETTINGS)
            "bluetooth" -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
            "location" -> Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
            "brightness", "display", "auto_rotate" -> Intent(Settings.ACTION_DISPLAY_SETTINGS)
            "volume", "media_volume", "ring_volume", "alarm_volume", "ringer_mode" ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Intent(Settings.Panel.ACTION_VOLUME)
                else Intent(Settings.ACTION_SOUND_SETTINGS)
            "airplane_mode" -> Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS)
            "battery_saver" -> Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)
            "hotspot" -> Intent(Settings.ACTION_WIRELESS_SETTINGS)
            "dnd", "notifications" -> Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
            "accessibility" -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            "storage" -> Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)
            "language" -> Intent(Settings.ACTION_LOCALE_SETTINGS)
            "date_time" -> Intent(Settings.ACTION_DATE_SETTINGS)
            "apps" -> Intent(Settings.ACTION_APPLICATION_SETTINGS)
            "privacy" -> Intent(Settings.ACTION_PRIVACY_SETTINGS)
            "security" -> Intent(Settings.ACTION_SECURITY_SETTINGS)
            else -> Intent(Settings.ACTION_SETTINGS)
        }
        val fallback = when (key) {
            "wifi" -> Intent(Settings.ACTION_WIFI_SETTINGS)
            "mobile_data" -> Intent(Settings.ACTION_WIRELESS_SETTINGS)
            "volume", "media_volume", "ring_volume", "alarm_volume", "ringer_mode" -> Intent(Settings.ACTION_SOUND_SETTINGS)
            "battery_saver" -> Intent(Intent.ACTION_POWER_USAGE_SUMMARY)
            else -> Intent(Settings.ACTION_SETTINGS)
        }
        return primary to fallback
    }

    private fun toggleFlashlight(context: Context, value: String): JSONObject {
        val enabled = parseBooleanValue(value)
            ?: return JSONObject().put("error", "invalid_value").put("expected", "on or off")
        val cm = context.getSystemService(CameraManager::class.java)
            ?: return JSONObject().put("result", "flashlight_unavailable")
        val camId = runCatching {
            cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            } ?: cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull() ?: return JSONObject().put("result", "flashlight_unavailable")

        return runCatching {
            cm.setTorchMode(camId, enabled)
            lastTorchState = enabled
            JSONObject()
                .put("result", "changed")
                .put("setting", "flashlight")
                .put("state", if (enabled) "on" else "off")
        }.getOrElse {
            JSONObject().put("result", "flashlight_failed").put("reason", it.message ?: "error")
        }
    }

    private fun adjustVolume(context: Context, stream: Int, label: String, value: String): JSONObject {
        val am = context.getSystemService(AudioManager::class.java)
            ?: return JSONObject().put("result", "audio_unavailable")
        val max = am.getStreamMaxVolume(stream).coerceAtLeast(1)
        val current = am.getStreamVolume(stream)
        val target = when {
            value == "mute" || value == "off" || value == "silent" -> 0
            value == "unmute" || value == "on" -> if (current == 0) (max * 0.6f).toInt().coerceAtLeast(1) else current
            value == "up" || value == "increase" || value == "louder" -> (current + (max / 5).coerceAtLeast(1)).coerceAtMost(max)
            value == "down" || value == "decrease" || value == "lower" -> (current - (max / 5).coerceAtLeast(1)).coerceAtLeast(0)
            value == "max" || value == "full" -> max
            else -> {
                val pct = parsePercent(value) ?: return openSettingsScreen(context, label)
                ((pct / 100f) * max).toInt().coerceIn(0, max)
            }
        }
        return runCatching {
            am.setStreamVolume(stream, target, 0)
            val pct = ((target * 100f) / max).toInt()
            if (stream == AudioManager.STREAM_MUSIC) {
                runCatching {
                    val callMax = am.getStreamMaxVolume(AudioManager.STREAM_VOICE_CALL).coerceAtLeast(1)
                    val callTarget = ((pct / 100f) * callMax).toInt().coerceIn(0, callMax)
                    am.setStreamVolume(AudioManager.STREAM_VOICE_CALL, callTarget, 0)
                }
            }
            JSONObject()
                .put("result", "changed")
                .put("setting", label)
                .put("percent", pct)
        }.getOrElse {
            openSettingsScreen(context, label)
                .put("note", "Permission or Do Not Disturb blocked direct volume change.")
        }
    }

    private fun setRingerMode(context: Context, value: String): JSONObject {
        val am = context.getSystemService(AudioManager::class.java)
            ?: return JSONObject().put("result", "audio_unavailable")
        val nm = context.getSystemService(NotificationManager::class.java)
        val mode = when {
            value.contains("silent") || value == "off" || value == "mute" -> AudioManager.RINGER_MODE_SILENT
            value.contains("vibrate") -> AudioManager.RINGER_MODE_VIBRATE
            value.contains("normal") || value.contains("ring") || value == "on" || value == "unmute" -> AudioManager.RINGER_MODE_NORMAL
            else -> return openSettingsScreen(context, "ringer_mode")
        }
        if (mode == AudioManager.RINGER_MODE_SILENT && nm != null && !nm.isNotificationPolicyAccessGranted) {
            return openSettingsScreen(context, "dnd")
                .put("result", "dnd_permission_required")
                .put("note", "Grant Do Not Disturb access to switch directly to silent.")
        }
        return runCatching {
            am.ringerMode = mode
            JSONObject()
                .put("result", "changed")
                .put("setting", "ringer_mode")
                .put("mode", readRingerMode(context))
        }.getOrElse {
            openSettingsScreen(context, "ringer_mode")
        }
    }

    private fun setBrightness(context: Context, value: String): JSONObject {
        if (!Settings.System.canWrite(context)) {
            val manage = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                data = "package:${context.packageName}".toUri()
            }
            startSafe(context, manage)
            return JSONObject()
                .put("result", "write_settings_permission_required")
                .put("setting", "brightness")
                .put("note", "Allow 'Modify system settings' once so Joya can adjust brightness directly.")
        }
        return runCatching {
            if (value == "auto" || value == "on") {
                Settings.System.putInt(
                    context.contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
                )
                JSONObject().put("result", "changed").put("setting", "brightness").put("auto", true)
            } else if (value == "manual" || value == "off") {
                Settings.System.putInt(
                    context.contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                )
                JSONObject().put("result", "changed").put("setting", "brightness").put("auto", false)
            } else {
                val curPct = readBrightnessPercent(context).coerceIn(0, 100)
                val targetPct = when (value) {
                    "up", "increase", "higher" -> (curPct + 20).coerceAtMost(100)
                    "down", "decrease", "lower" -> (curPct - 20).coerceAtLeast(5)
                    "max", "full" -> 100
                    "min", "low" -> 5
                    else -> parsePercent(value) ?: return openSettingsScreen(context, "brightness")
                }
                Settings.System.putInt(
                    context.contentResolver,
                    Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
                )
                val raw = ((targetPct / 100f) * 255f).toInt().coerceIn(1, 255)
                Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, raw)
                JSONObject().put("result", "changed").put("setting", "brightness").put("percent", targetPct)
            }
        }.getOrElse {
            openSettingsScreen(context, "brightness")
        }
    }

    private fun setAutoRotate(context: Context, value: String): JSONObject {
        val enabled = parseBooleanValue(value) ?: return openSettingsScreen(context, "auto_rotate")
        if (!Settings.System.canWrite(context)) {
            val manage = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
                data = "package:${context.packageName}".toUri()
            }
            startSafe(context, manage)
            return JSONObject()
                .put("result", "write_settings_permission_required")
                .put("setting", "auto_rotate")
        }
        return runCatching {
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.ACCELEROMETER_ROTATION,
                if (enabled) 1 else 0
            )
            JSONObject().put("result", "changed").put("setting", "auto_rotate").put("enabled", enabled)
        }.getOrElse {
            openSettingsScreen(context, "auto_rotate")
        }
    }

    internal fun parseBooleanValue(raw: String): Boolean? {
        val v = raw.trim().lowercase(Locale.ROOT)
        return when {
            v in setOf("on", "enable", "enabled", "true", "yes", "1", "चालू", "ऑन") -> true
            v in setOf("off", "disable", "disabled", "false", "no", "0", "बंद", "ऑफ") -> false
            else -> null
        }
    }

    internal fun parsePercent(raw: String): Int? {
        val digits = raw.replace("%", "").trim().toIntOrNull() ?: return null
        return digits.coerceIn(0, 100)
    }

    private fun readWifiEnabled(ctx: Context): Boolean = runCatching {
        val wm = ctx.getSystemService(WifiManager::class.java)
        wm?.isWifiEnabled ?: false
    }.getOrDefault(false)

    private fun readWifiConnected(ctx: Context): Boolean = runCatching {
        val cm = ctx.getSystemService(ConnectivityManager::class.java) ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }.getOrDefault(false)

    private fun readBluetoothEnabled(ctx: Context): String = runCatching {
        val bm = ctx.getSystemService(BluetoothManager::class.java)
        when (bm?.adapter?.isEnabled) {
            true -> "on"
            false -> "off"
            null -> "unavailable"
        }
    }.getOrDefault("permission_required")

    private fun readLocationEnabled(ctx: Context): Boolean = runCatching {
        val lm = ctx.getSystemService(LocationManager::class.java) ?: return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lm.isLocationEnabled
        } else {
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }
    }.getOrDefault(false)

    private fun readAirplaneMode(ctx: Context): Boolean = runCatching {
        Settings.Global.getInt(ctx.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
    }.getOrDefault(false)

    private fun readAutoRotate(ctx: Context): Boolean = runCatching {
        Settings.System.getInt(ctx.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
    }.getOrDefault(false)

    private fun readBrightnessPercent(ctx: Context): Int = runCatching {
        val raw = Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
        ((raw * 100f) / 255f).toInt().coerceIn(0, 100)
    }.getOrDefault(-1)

    private fun readBrightnessAuto(ctx: Context): Boolean = runCatching {
        Settings.System.getInt(
            ctx.contentResolver,
            Settings.System.SCREEN_BRIGHTNESS_MODE,
            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        ) == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
    }.getOrDefault(false)

    private fun readRingerMode(ctx: Context): String = runCatching {
        val am = ctx.getSystemService(AudioManager::class.java) ?: return "unknown"
        when (am.ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> "silent"
            AudioManager.RINGER_MODE_VIBRATE -> "vibrate"
            AudioManager.RINGER_MODE_NORMAL -> "normal"
            else -> "unknown"
        }
    }.getOrDefault("unknown")

    private fun readVolumePercent(ctx: Context, stream: Int): Int = runCatching {
        val am = ctx.getSystemService(AudioManager::class.java) ?: return -1
        val max = am.getStreamMaxVolume(stream).coerceAtLeast(1)
        ((am.getStreamVolume(stream) * 100f) / max).toInt().coerceIn(0, 100)
    }.getOrDefault(-1)

    private fun readBatterySaver(ctx: Context): Boolean = runCatching {
        ctx.getSystemService(PowerManager::class.java)?.isPowerSaveMode ?: false
    }.getOrDefault(false)

    private fun readDndEnabled(ctx: Context): Boolean = runCatching {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return false
        nm.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
    }.getOrDefault(false)

    private fun startSafe(ctx: Context, intent: Intent): Boolean = runCatching {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(intent)
        true
    }.getOrDefault(false)
}
