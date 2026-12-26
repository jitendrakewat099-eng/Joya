package com.Lia.assistant.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.Lia.assistant.data.ApiKeyStore
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.voice.VoiceForegroundService
import com.Lia.assistant.voice.ZoyaGlowController

/**
 * Returns a safe toggle callback for Always-On continuous Gemini Live listening backed by [VoiceForegroundService].
 * Verifies API key and runtime RECORD_AUDIO permission before starting the foreground service.
 */
@Composable
fun rememberAlwaysOnToggle(appState: NovaAppState): (Boolean) -> Unit {
    val context = LocalContext.current

    fun startAlwaysOn() {
        appState.applyAlwaysOnEnabled(true)
        VoiceForegroundService.start(context)
        ZoyaGlowController.triggerAlert(
            alert = "wake_word_zoya",
            label = "Always-On",
            holdMs = 3_000L
        )
        Toast.makeText(context, "${appState.assistantName} Always-On चालू है", Toast.LENGTH_SHORT).show()
    }

    val micLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startAlwaysOn()
        } else {
            appState.applyAlwaysOnEnabled(false)
            Toast.makeText(
                context,
                "Always-On के लिए Microphone permission ज़रूरी है",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    return { enabled ->
        if (!enabled) {
            appState.applyAlwaysOnEnabled(false)
            if (appState.wakeWordEnabled) {
                VoiceForegroundService.returnToStandby(context)
            } else {
                VoiceForegroundService.stop(context)
            }
            Toast.makeText(context, "${appState.assistantName} Always-On बंद किया गया", Toast.LENGTH_SHORT).show()
        } else if (!ApiKeyStore.hasKey(context)) {
            appState.applyAlwaysOnEnabled(false)
            Toast.makeText(
                context,
                "पहले Settings में Gemini API key डालें",
                Toast.LENGTH_SHORT
            ).show()
        } else {
            val hasMic = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (hasMic) {
                startAlwaysOn()
            } else {
                micLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
    }
}

/**
 * Toggle callback for 24/7 Call-to-Talk Wake-Word Standby mode.
 * Uses lightweight on-device SpeechRecognizer until the user calls Joya by name,
 * then hands off cleanly to Gemini Live Speech-to-Speech.
 */
@Composable
fun rememberWakeStandbyToggle(appState: NovaAppState): (Boolean) -> Unit {
    val context = LocalContext.current

    fun startStandby() {
        appState.applyWakeWordEnabled(true)
        VoiceForegroundService.startStandby(context)
        ZoyaGlowController.triggerAlert(
            alert = "wake_word_zoya",
            label = "24/7 Standby",
            holdMs = 2_500L
        )
        Toast.makeText(
            context,
            "24/7 लाइव तैयार — \"${appState.wakePhrase}\" बोलिए",
            Toast.LENGTH_SHORT
        ).show()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val micOk = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (micOk) {
            startStandby()
        } else {
            appState.applyWakeWordEnabled(false)
            Toast.makeText(
                context,
                "24/7 वेक-अप के लिए Microphone अनुमति ज़रूरी है",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    return { enabled ->
        if (!enabled) {
            appState.applyWakeWordEnabled(false)
            if (!appState.alwaysOnEnabled) {
                VoiceForegroundService.stop(context)
            }
            Toast.makeText(context, "24/7 वेक-अप मोड बंद किया गया", Toast.LENGTH_SHORT).show()
        } else if (!ApiKeyStore.hasKey(context)) {
            appState.applyWakeWordEnabled(false)
            Toast.makeText(
                context,
                "पहले Settings में Gemini API key डालें",
                Toast.LENGTH_SHORT
            ).show()
        } else {
            val hasMic = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            val hasNotif = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            if (hasMic && hasNotif) {
                startStandby()
            } else {
                val perms = buildList {
                    if (!hasMic) add(Manifest.permission.RECORD_AUDIO)
                    if (!hasNotif && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        add(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }.toTypedArray()
                permissionLauncher.launch(perms)
            }
        }
    }
}
