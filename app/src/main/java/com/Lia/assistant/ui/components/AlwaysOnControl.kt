package com.Lia.assistant.ui.components

import android.Manifest
import android.content.pm.PackageManager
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
 * Returns a safe toggle callback for Always-On listening backed by [VoiceForegroundService].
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
            VoiceForegroundService.stop(context)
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
