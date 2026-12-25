package com.Lia.assistant.core

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.Lia.assistant.MainActivity
import com.Lia.assistant.R
import com.Lia.assistant.data.NovaPreferences
import com.Lia.assistant.voice.LocalTtsFallback
import com.Lia.assistant.voice.ZoyaGlowController
import java.time.ZonedDateTime

enum class JoyaAlarmType(val requestCode: Int, val action: String) {
    MORNING_GREETING(5101, "com.Lia.assistant.ALARM_MORNING_GREETING"),
    NIGHT_GREETING(5102, "com.Lia.assistant.ALARM_NIGHT_GREETING"),
    VOICE_ALARM(5103, "com.Lia.assistant.ALARM_VOICE")
}

/**
 * Schedules real Android AlarmManager alarms so morning greetings, good-night reminders,
 * and voice-set wake alarms fire and speak in Hindi TTS even when the app is closed.
 */
object JoyaAlarmScheduler {
    fun nextTriggerMillis(hour24: Int, minute: Int, nowIst: ZonedDateTime = IstTimeHelper.nowIst()): Long {
        var candidate = nowIst
            .withHour(hour24.coerceIn(0, 23))
            .withMinute(minute.coerceIn(0, 59))
            .withSecond(0)
            .withNano(0)
        if (!candidate.isAfter(nowIst)) {
            candidate = candidate.plusDays(1)
        }
        return candidate.toInstant().toEpochMilli()
    }

    fun schedule(
        context: Context,
        type: JoyaAlarmType,
        hour24: Int,
        minute: Int,
        spokenLabel: String = ""
    ): Long {
        val ctx = context.applicationContext
        val triggerMs = nextTriggerMillis(hour24, minute)
        val alarmManager = ctx.getSystemService(AlarmManager::class.java) ?: return triggerMs
        val pi = buildPendingIntent(ctx, type, hour24, minute, spokenLabel)

        runCatching {
            val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                alarmManager.canScheduleExactAlarms()
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
            }
        }
        return triggerMs
    }

    fun cancel(context: Context, type: JoyaAlarmType) {
        val ctx = context.applicationContext
        val alarmManager = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = buildPendingIntent(ctx, type, 0, 0, "")
        runCatching { alarmManager.cancel(pi) }
    }

    fun syncDailyGreetings(
        context: Context,
        morningEnabled: Boolean,
        morningHour: Int,
        morningMinute: Int,
        nightEnabled: Boolean,
        nightHour: Int,
        nightMinute: Int
    ) {
        if (morningEnabled) {
            schedule(context, JoyaAlarmType.MORNING_GREETING, morningHour, morningMinute)
        } else {
            cancel(context, JoyaAlarmType.MORNING_GREETING)
        }
        if (nightEnabled) {
            schedule(context, JoyaAlarmType.NIGHT_GREETING, nightHour, nightMinute)
        } else {
            cancel(context, JoyaAlarmType.NIGHT_GREETING)
        }
    }

    private fun buildPendingIntent(
        ctx: Context,
        type: JoyaAlarmType,
        hour24: Int,
        minute: Int,
        spokenLabel: String
    ): PendingIntent {
        val intent = Intent(ctx, JoyaAlarmReceiver::class.java).apply {
            action = type.action
            putExtra(EXTRA_ALARM_TYPE, type.name)
            putExtra(EXTRA_HOUR, hour24)
            putExtra(EXTRA_MINUTE, minute)
            putExtra(EXTRA_LABEL, spokenLabel)
        }
        return PendingIntent.getBroadcast(
            ctx,
            type.requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    internal const val EXTRA_ALARM_TYPE = "alarm_type"
    internal const val EXTRA_HOUR = "alarm_hour"
    internal const val EXTRA_MINUTE = "alarm_minute"
    internal const val EXTRA_LABEL = "alarm_label"
}

class JoyaAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val rawType = intent.getStringExtra(JoyaAlarmScheduler.EXTRA_ALARM_TYPE) ?: return
        val type = runCatching { JoyaAlarmType.valueOf(rawType) }.getOrNull() ?: return
        val hour = intent.getIntExtra(JoyaAlarmScheduler.EXTRA_HOUR, 7)
        val minute = intent.getIntExtra(JoyaAlarmScheduler.EXTRA_MINUTE, 0)
        val label = intent.getStringExtra(JoyaAlarmScheduler.EXTRA_LABEL).orEmpty()
            .ifBlank { IstTimeHelper.formatHindiLabel(hour, minute) }
        val owner = NovaPreferences.getString(context, NovaPreferences.Keys.USER_NAME, "जितेंद्र")
            .ifBlank { "जितेंद्र" }

        val spokenText = when (type) {
            JoyaAlarmType.MORNING_GREETING -> {
                val timeStr = IstTimeHelper.formatSpokenHindi(IstTimeHelper.nowIst())
                ZoyaGlowController.triggerAlert("good_morning_mode", "Good Morning", holdMs = 8_000L, playChime = true)
                JoyaAlarmScheduler.schedule(context, JoyaAlarmType.MORNING_GREETING, hour, minute)
                "उठ जाओ $owner जी, गुड मॉर्निंग, सुबह हो गई है। अभी समय $timeStr"
            }
            JoyaAlarmType.NIGHT_GREETING -> {
                ZoyaGlowController.triggerAlert("good_night_mode", "Good Night", holdMs = 8_000L, playChime = true)
                JoyaAlarmScheduler.schedule(context, JoyaAlarmType.NIGHT_GREETING, hour, minute)
                "गुड नाइट $owner जी, अब सो जाइए, कल सुबह मिलते हैं।"
            }
            JoyaAlarmType.VOICE_ALARM -> {
                ZoyaGlowController.triggerAlert("alarm_reminder", label.take(20), holdMs = 10_000L, playChime = true)
                NovaPreferences.putBoolean(context, NovaPreferences.Keys.CUSTOM_ALARM_ENABLED, false)
                "उठ जाओ $owner जी, $label हो गए हैं।"
            }
        }

        postNotification(context, type, spokenText)
        LocalTtsFallback.speak(context, spokenText)
    }

    private fun postNotification(context: Context, type: JoyaAlarmType, body: String) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channelId = "joya_alarms"
        val channel = NotificationChannel(
            channelId,
            "Joya Alarms & Greetings",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Morning/night greetings and voice-set wake alarms"
        }
        manager.createNotificationChannel(channel)

        val openIntent = PendingIntent.getActivity(
            context,
            type.requestCode,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = when (type) {
            JoyaAlarmType.MORNING_GREETING -> "गुड मॉर्निंग"
            JoyaAlarmType.NIGHT_GREETING -> "गुड नाइट"
            JoyaAlarmType.VOICE_ALARM -> "अलार्म"
        }

        val notif = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()

        runCatching { manager.notify(type.requestCode, notif) }
    }
}
