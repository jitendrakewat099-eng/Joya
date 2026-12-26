package com.Lia.assistant.core

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.Lia.assistant.MainActivity
import com.Lia.assistant.R
import com.Lia.assistant.data.AssistantBrand
import com.Lia.assistant.data.NovaPreferences

/**
 * Restores scheduled morning/night greetings and active voice alarms after device reboot.
 * On Android 14+, microphone foreground services cannot start silently from BOOT_COMPLETED,
 * so when Always-On was enabled we post a tap-to-resume notification instead of crashing.
 */
class JoyaBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        val morningOn = NovaPreferences.getBoolean(context, NovaPreferences.Keys.MORNING_GREETING_ENABLED, false)
        val morningH = NovaPreferences.getInt(context, NovaPreferences.Keys.MORNING_GREETING_HOUR, 7)
        val morningM = NovaPreferences.getInt(context, NovaPreferences.Keys.MORNING_GREETING_MINUTE, 0)
        val nightOn = NovaPreferences.getBoolean(context, NovaPreferences.Keys.NIGHT_GREETING_ENABLED, false)
        val nightH = NovaPreferences.getInt(context, NovaPreferences.Keys.NIGHT_GREETING_HOUR, 22)
        val nightM = NovaPreferences.getInt(context, NovaPreferences.Keys.NIGHT_GREETING_MINUTE, 30)

        JoyaAlarmScheduler.syncDailyGreetings(
            context = context,
            morningEnabled = morningOn,
            morningHour = morningH,
            morningMinute = morningM,
            nightEnabled = nightOn,
            nightHour = nightH,
            nightMinute = nightM
        )

        val customOn = NovaPreferences.getBoolean(context, NovaPreferences.Keys.CUSTOM_ALARM_ENABLED, false)
        if (customOn) {
            val h = NovaPreferences.getInt(context, NovaPreferences.Keys.CUSTOM_ALARM_HOUR, 6)
            val m = NovaPreferences.getInt(context, NovaPreferences.Keys.CUSTOM_ALARM_MINUTE, 0)
            val label = NovaPreferences.getString(context, NovaPreferences.Keys.CUSTOM_ALARM_LABEL, "")
            JoyaAlarmScheduler.schedule(context, JoyaAlarmType.VOICE_ALARM, h, m, label)
        }

        val alwaysOn = NovaPreferences.getBoolean(context, NovaPreferences.Keys.ALWAYS_ON_ENABLED, false)
        val wakeStandby = NovaPreferences.getBoolean(context, NovaPreferences.Keys.WAKE_WORD_ENABLED, false)
        if (alwaysOn || wakeStandby) {
            postResumeNotification(context)
        }
    }

    private fun postResumeNotification(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val channelId = "joya_boot_resume"
        manager.createNotificationChannel(
            NotificationChannel(
                channelId,
                "Joya Resume Listening",
                NotificationManager.IMPORTANCE_DEFAULT
            )
        )
        val name = NovaPreferences.getString(context, NovaPreferences.Keys.ASSISTANT_NAME, AssistantBrand.NAME)
            .ifBlank { AssistantBrand.NAME }
        val pi = PendingIntent.getActivity(
            context,
            5201,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("$name को फिर चालू करने के लिए टैप करें")
            .setContentText("फ़ोन रीस्टार्ट हुआ — Always-On सुनना शुरू करने के लिए खोलें")
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()
        runCatching { manager.notify(5201, notif) }
    }
}
