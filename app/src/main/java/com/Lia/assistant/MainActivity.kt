package com.Lia.assistant

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.forge.ForgeController
import com.Lia.assistant.license.AccessKeyManager
import com.Lia.assistant.ui.fx.ListeningEdgeGlowDialogHost
import com.Lia.assistant.ui.navigation.NovaApp
import com.Lia.assistant.ui.screens.splash.LiaSplash3D
import com.Lia.assistant.ui.screens.splash.SplashSession
import com.Lia.assistant.ui.theme.NovaTheme
import com.Lia.assistant.voice.VoiceForegroundService
import com.Lia.assistant.voice.VoiceSessionManager
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleForgeIntent(intent)
        AccessKeyManager.refreshInfo(applicationContext)

        setContent {
            val appState = remember { NovaAppState(applicationContext) }
            var showSplash by remember { mutableStateOf(!SplashSession.played) }
            val voiceState by VoiceSessionManager.state.collectAsStateWithLifecycle()
            val voiceActive by VoiceSessionManager.isActive.collectAsStateWithLifecycle()
            val voiceAmp by VoiceSessionManager.amplitude.collectAsStateWithLifecycle()

            NovaTheme(mode = appState.themeMode, reducedMotion = appState.reducedMotion) {
                Box(modifier = Modifier.fillMaxSize()) {
                    NovaApp(appState = appState)

                    if (showSplash) {
                        LiaSplash3D(
                            assistantName = appState.assistantName,
                            onFinished = { showSplash = false }
                        )
                    }

                    ListeningEdgeGlowDialogHost(
                        state = voiceState,
                        active = voiceActive,
                        amplitude = voiceAmp
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleForgeIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch {
            val stillValid = AccessKeyManager.liveCheck(applicationContext)
            if (!stillValid && VoiceSessionManager.isActive.value) {
                VoiceForegroundService.stop(applicationContext)
            }
        }
    }

    private fun handleForgeIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(ForgeController.EXTRA_OPEN_FORGE, false) == true) {
            ForgeController.requestOpen()
            intent.removeExtra(ForgeController.EXTRA_OPEN_FORGE)
        }
    }
}
