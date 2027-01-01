package com.Lia.assistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.Lia.assistant.action.YouTubeQueueStore
import com.Lia.assistant.core.JoyaPatternLockStore
import com.Lia.assistant.data.ApiKeyStore
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.data.NovaPreferences
import com.Lia.assistant.forge.ForgeController
import com.Lia.assistant.license.AccessKeyManager
import com.Lia.assistant.ui.components.Joya3DAmbientGlowOverlay
import com.Lia.assistant.ui.components.PatternLockGateOverlay
import com.Lia.assistant.ui.components.YouTubeNowPlayingCard
import com.Lia.assistant.ui.navigation.NovaApp
import com.Lia.assistant.ui.screens.splash.LiaSplash3D
import com.Lia.assistant.ui.screens.splash.SplashSession
import com.Lia.assistant.ui.theme.NovaTheme
import com.Lia.assistant.voice.VoiceForegroundService
import com.Lia.assistant.voice.VoiceServiceMode
import com.Lia.assistant.voice.VoiceSessionManager
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleForgeIntent(intent)
        JoyaPatternLockStore.init(applicationContext)
        com.Lia.assistant.core.JoyaModeStore.init(applicationContext)
        if (!NovaPreferences.getBoolean(applicationContext, "auto_read_default_off_v1", false)) {
            NovaPreferences.putBoolean(applicationContext, NovaPreferences.Keys.AUTO_READ_ALL_NOTIFICATIONS, false)
            NovaPreferences.putBoolean(applicationContext, "auto_read_default_off_v1", true)
        }
        AccessKeyManager.refreshInfo(applicationContext)
        resumeWakeStandbyIfEnabled()

        setContent {
            val appState = remember { NovaAppState(applicationContext) }
            var showSplash by remember { mutableStateOf(!SplashSession.played) }
            val isJoyaLocked by JoyaPatternLockStore.isLocked.collectAsStateWithLifecycle()
            val nowPlayingVideo by YouTubeQueueStore.nowPlaying.collectAsStateWithLifecycle()
            var lighting3dEnabled by remember {
                val saved = NovaPreferences.getBoolean(applicationContext, NovaPreferences.Keys.LIGHTING_3D_ENABLED, true)
                com.Lia.assistant.ui.components.Joya3DLightingController.setEnabled(saved)
                mutableStateOf(saved)
            }

            NovaTheme(
                mode = appState.themeMode,
                reducedMotion = appState.reducedMotion,
                appThemeConfig = appState.appThemeConfig
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    NovaApp(appState = appState)

                    Joya3DAmbientGlowOverlay(
                        enabled = lighting3dEnabled,
                        reducedMotion = appState.reducedMotion
                    )

                    if (!isJoyaLocked && !showSplash) {
                        YouTubeNowPlayingCard(
                            video = nowPlayingVideo,
                            onDismiss = { YouTubeQueueStore.dismissNowPlaying() },
                            modifier = Modifier.align(Alignment.TopCenter)
                        )
                    }

                    if (isJoyaLocked && !showSplash) {
                        PatternLockGateOverlay(assistantName = appState.assistantName)
                    }

                    if (showSplash) {
                        LiaSplash3D(
                            assistantName = appState.assistantName,
                            onFinished = { showSplash = false }
                        )
                    }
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

    private fun resumeWakeStandbyIfEnabled() {
        val ctx = applicationContext
        val wakeEnabled = NovaPreferences.getBoolean(ctx, NovaPreferences.Keys.WAKE_WORD_ENABLED, false)
        if (!wakeEnabled) return
        if (VoiceForegroundService.mode.value != VoiceServiceMode.STOPPED) return
        if (VoiceSessionManager.isActive.value) return
        if (!ApiKeyStore.hasKey(ctx)) return
        val hasMic = ContextCompat.checkSelfPermission(
            ctx,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMic) return
        runCatching { VoiceForegroundService.startStandby(ctx) }
    }

    private fun handleForgeIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(ForgeController.EXTRA_OPEN_FORGE, false) == true) {
            ForgeController.requestOpen()
            intent.removeExtra(ForgeController.EXTRA_OPEN_FORGE)
        }
    }
}
