package com.Lia.assistant.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.Lia.assistant.MainActivity
import com.Lia.assistant.R
import com.Lia.assistant.action.IncomingCallAnnouncer
import com.Lia.assistant.data.AssistantBrand
import com.Lia.assistant.data.NovaPreferences
import com.Lia.assistant.ui.fx.OverlayEdgeGlowController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class VoiceServiceMode {
    STOPPED,
    STANDBY,
    LIVE
}

class VoiceForegroundService : Service() {
    companion object {
        const val ACTION_START = "com.Lia.assistant.action.VOICE_START"
        const val ACTION_START_STANDBY = "com.Lia.assistant.action.VOICE_START_STANDBY"
        const val ACTION_RETURN_TO_STANDBY = "com.Lia.assistant.action.VOICE_RETURN_TO_STANDBY"
        const val ACTION_STOP = "com.Lia.assistant.action.VOICE_STOP"
        const val EXTRA_WAKE_COMMAND = "extra_wake_command"
        const val EXTRA_FROM_WAKE_WORD = "extra_from_wake_word"

        private const val CHANNEL_ID = "lia_voice_session"
        private const val NOTIFICATION_ID = 4101
        private const val WAKE_LOCK_LEASE_MS = 25L * 60_000L
        private const val WAKE_LOCK_RENEW_MS = 20L * 60_000L

        private val _mode = MutableStateFlow(VoiceServiceMode.STOPPED)
        val mode: StateFlow<VoiceServiceMode> = _mode.asStateFlow()

        fun start(context: Context, fromWakeWord: Boolean = false, wakeCommand: String = "") {
            val intent = Intent(context, VoiceForegroundService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_FROM_WAKE_WORD, fromWakeWord)
                if (wakeCommand.isNotBlank()) putExtra(EXTRA_WAKE_COMMAND, wakeCommand)
            }
            context.startForegroundService(intent)
        }

        fun startStandby(context: Context) {
            val intent = Intent(context, VoiceForegroundService::class.java).apply {
                action = ACTION_START_STANDBY
            }
            context.startForegroundService(intent)
        }

        fun returnToStandby(context: Context) {
            val intent = Intent(context, VoiceForegroundService::class.java).apply {
                action = ACTION_RETURN_TO_STANDBY
            }
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, VoiceForegroundService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var wakeLock: PowerManager.WakeLock? = null
    private var wakeLockRenewJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_START
        if (action == ACTION_STOP) {
            stopAllAndFinish()
            return START_NOT_STICKY
        }

        val name = NovaPreferences.getString(this, NovaPreferences.Keys.ASSISTANT_NAME, AssistantBrand.NAME)
            .ifBlank { AssistantBrand.NAME }
        val wakePhrase = NovaPreferences.getString(
            this,
            NovaPreferences.Keys.WAKE_PHRASE,
            WakeWordMatcher.DEFAULT_WAKE_PHRASE
        ).ifBlank { WakeWordMatcher.DEFAULT_WAKE_PHRASE }

        ensureNotificationChannel(name)

        when (action) {
            ACTION_START_STANDBY, ACTION_RETURN_TO_STANDBY -> {
                val notification = buildStandbyNotification(name, wakePhrase)
                promoteForeground(notification, includeCamera = false)
                // Save battery in standby: do not hold a continuous partial CPU wake lock.
                stopWakeLockRenewLoop()
                releaseWakeLock()
                VoiceSessionManager.stop()
                OverlayEdgeGlowController.hide()
                _mode.value = VoiceServiceMode.STANDBY
                IncomingCallAnnouncer.start(applicationContext) { callerLabel ->
                    if (QuietModeController.isSilencedNow()) return@start
                    val spoken = ZoyaCallHelper.formatAnnouncement(
                        template = "बॉस, {caller_name} का फ़ोन आ रहा है।",
                        callerDisplayName = callerLabel,
                        phoneE164 = null
                    )
                    ZoyaGlowController.triggerAlert("call_alert", callerLabel.take(20), holdMs = 8_000L, playChime = true)
                    LocalTtsFallback.speak(applicationContext, spoken)
                }
                WakeWordStandbyManager.start(applicationContext) { trailingCommand ->
                    // Mic is already released by WakeWordStandbyManager before invoking this callback.
                    acquireHandoffWakeLock()
                    start(applicationContext, fromWakeWord = true, wakeCommand = trailingCommand)
                }
                return START_STICKY
            }
            else -> {
                val notification = buildLiveNotification(name)
                promoteForeground(notification, includeCamera = true)
                startWakeLockRenewLoop()
                WakeWordStandbyManager.markLiveActive()
                val fromWake = intent?.getBooleanExtra(EXTRA_FROM_WAKE_WORD, false) == true
                val wakeCmd = intent?.getStringExtra(EXTRA_WAKE_COMMAND).orEmpty()
                if (fromWake) {
                    VoiceSessionManager.queueWakeTrigger(wakeCmd)
                }
                _mode.value = VoiceServiceMode.LIVE
                VoiceSessionManager.start(applicationContext)
                OverlayEdgeGlowController.show(applicationContext)
                return START_STICKY
            }
        }
    }

    override fun onDestroy() {
        stopWakeLockRenewLoop()
        WakeWordStandbyManager.stop()
        IncomingCallAnnouncer.stop(applicationContext)
        releaseWakeLock()
        OverlayEdgeGlowController.hide()
        _mode.value = VoiceServiceMode.STOPPED
        super.onDestroy()
    }

    private fun stopAllAndFinish() {
        stopWakeLockRenewLoop()
        WakeWordStandbyManager.stop()
        IncomingCallAnnouncer.stop(applicationContext)
        VoiceSessionManager.stop()
        OverlayEdgeGlowController.hide()
        releaseWakeLock()
        _mode.value = VoiceServiceMode.STOPPED
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun promoteForeground(notification: Notification, includeCamera: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val micType = ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            val desiredType = if (includeCamera && LiveCameraController.hasPermission(this)) {
                micType or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            } else {
                micType
            }
            val started = runCatching {
                startForeground(NOTIFICATION_ID, notification, desiredType)
            }.isSuccess
            if (!started && desiredType != micType) {
                runCatching { startForeground(NOTIFICATION_ID, notification, micType) }
            }
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startWakeLockRenewLoop() {
        acquireWakeLockLease()
        if (wakeLockRenewJob?.isActive == true) return
        wakeLockRenewJob = serviceScope.launch {
            while (true) {
                delay(WAKE_LOCK_RENEW_MS)
                acquireWakeLockLease()
            }
        }
    }

    private fun stopWakeLockRenewLoop() {
        wakeLockRenewJob?.cancel()
        wakeLockRenewJob = null
    }

    private fun acquireHandoffWakeLock() {
        runCatching {
            val pm = getSystemService(PowerManager::class.java) ?: return
            pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Joya:WakeHandoff").apply {
                setReferenceCounted(false)
                acquire(10_000L)
            }
        }
    }

    private fun acquireWakeLockLease() {
        runCatching {
            val pm = getSystemService(PowerManager::class.java) ?: return
            val existing = wakeLock
            if (existing != null) {
                existing.acquire(WAKE_LOCK_LEASE_MS)
                return
            }
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Joya:AlwaysOnMic").apply {
                setReferenceCounted(false)
                acquire(WAKE_LOCK_LEASE_MS)
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            wakeLock?.let { if (it.isHeld) it.release() }
        }
        wakeLock = null
    }

    private fun ensureNotificationChannel(assistantName: String) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "$assistantName voice session",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_voice_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun openAppPendingIntent(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun stopPendingIntent(): PendingIntent = PendingIntent.getService(
        this,
        1,
        Intent(this, VoiceForegroundService::class.java).apply { action = ACTION_STOP },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun talkNowPendingIntent(): PendingIntent = PendingIntent.getService(
        this,
        2,
        Intent(this, VoiceForegroundService::class.java).apply {
            action = ACTION_START
            putExtra(EXTRA_FROM_WAKE_WORD, true)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private fun buildStandbyNotification(assistantName: String, wakePhrase: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("$assistantName 24/7 तैयार है")
            .setContentText("\"$wakePhrase\" बोलिए — मैं तुरंत सुन लूँगी")
            .setOngoing(true)
            .setContentIntent(openAppPendingIntent())
            .addAction(0, getString(R.string.action_talk_now), talkNowPendingIntent())
            .addAction(0, getString(R.string.action_stop), stopPendingIntent())
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()

    private fun buildLiveNotification(assistantName: String): Notification {
        val wakeEnabled = NovaPreferences.getBoolean(this, NovaPreferences.Keys.WAKE_WORD_ENABLED, false)
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("$assistantName लाइव सुन रही है")
            .setContentText("बात करने के लिए टैप करें")
            .setOngoing(true)
            .setContentIntent(openAppPendingIntent())
            .setCategory(NotificationCompat.CATEGORY_CALL)

        if (wakeEnabled) {
            val standbyIntent = PendingIntent.getService(
                this,
                3,
                Intent(this, VoiceForegroundService::class.java).apply { action = ACTION_RETURN_TO_STANDBY },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, getString(R.string.action_standby), standbyIntent)
        }
        builder.addAction(0, getString(R.string.action_stop), stopPendingIntent())
        return builder.build()
    }
}
