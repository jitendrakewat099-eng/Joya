package com.Lia.assistant.ui.screens.voice

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Lia.assistant.data.ApiKeyStore
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.ui.components.NovaButton
import com.Lia.assistant.ui.components.NovaButtonStyle
import com.Lia.assistant.ui.components.NovaVoiceRingVisualizer
import com.Lia.assistant.ui.fx.LiaOrb3D
import com.Lia.assistant.ui.theme.InstrumentSerifFamily
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaRadii
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.ui.theme.nightSky
import com.Lia.assistant.ui.theme.rememberDeviceTilt
import com.Lia.assistant.voice.VoiceForegroundService
import com.Lia.assistant.voice.VoiceSessionManager

@Composable
fun VoiceScreen(
    appState: NovaAppState,
    onClose: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalNovaColors.current
    val tilt by rememberDeviceTilt()

    val orbState by VoiceSessionManager.state.collectAsStateWithLifecycle()
    val amplitude by VoiceSessionManager.amplitude.collectAsStateWithLifecycle()
    val muted by VoiceSessionManager.muted.collectAsStateWithLifecycle()
    val statusText by VoiceSessionManager.statusText.collectAsStateWithLifecycle()
    val lastUser by VoiceSessionManager.lastUserTranscript.collectAsStateWithLifecycle()
    val lastAssistant by VoiceSessionManager.lastAssistantTranscript.collectAsStateWithLifecycle()
    val lastError by VoiceSessionManager.lastError.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasApiKey by remember { mutableStateOf(ApiKeyStore.hasKey(context)) }

    androidx.compose.runtime.DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasApiKey = ApiKeyStore.hasKey(context)
                hasMicPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val micGranted = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        hasMicPermission = micGranted
        if (micGranted && ApiKeyStore.hasKey(context)) {
            VoiceForegroundService.start(context)
        }
    }

    LaunchedEffect(hasApiKey, hasMicPermission) {
        if (!hasApiKey) return@LaunchedEffect
        if (hasMicPermission) {
            // Starts the foreground service; intentionally does NOT stop on dispose
            VoiceForegroundService.start(context)
        } else {
            val perms = buildList {
                add(Manifest.permission.RECORD_AUDIO)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }.toTypedArray()
            permissionLauncher.launch(perms)
        }
    }

    val ambientColor = when (orbState) {
        NovaOrbState.LISTENING -> colors.lagoon
        NovaOrbState.SPEAKING -> colors.lotus
        NovaOrbState.ERROR -> colors.error
        NovaOrbState.CONNECTING -> colors.accentSecondary
        else -> colors.accent
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .nightSky(ambientColor, tilt.x, tilt.y)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(NovaSpacing.xl)
    ) {
        // Subtle top label
        Text(
            text = "${appState.assistantName} · ${appState.personality.displayName}",
            style = MaterialTheme.typography.labelLarge,
            color = colors.textSecondary,
            modifier = Modifier.align(Alignment.TopCenter)
        )

        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (orbState == NovaOrbState.SPEAKING) {
                    NovaVoiceRingVisualizer(
                        amplitude = amplitude,
                        color = colors.accent,
                        modifier = Modifier.size(300.dp),
                        bars = 48
                    )
                }
                LiaOrb3D(
                    state = when {
                        !hasApiKey || !hasMicPermission -> NovaOrbState.ERROR
                        else -> orbState
                    },
                    size = 240.dp,
                    amplitude = amplitude,
                    style = appState.orbStyle,
                    assistantName = appState.assistantName
                )
            }

            Spacer(Modifier.height(NovaSpacing.xl))

            val caption = when {
                !hasApiKey -> "Add your Gemini API key in Settings to start talking."
                !hasMicPermission -> "Microphone permission is needed to hear you."
                !lastError.isNullOrBlank() && orbState == NovaOrbState.ERROR -> lastError.orEmpty()
                else -> statusText
            }
            Text(
                text = caption,
                fontFamily = InstrumentSerifFamily,
                fontStyle = FontStyle.Italic,
                style = MaterialTheme.typography.headlineMedium,
                color = if (orbState == NovaOrbState.ERROR || !hasApiKey || !hasMicPermission) {
                    colors.error
                } else colors.textPrimary,
                textAlign = TextAlign.Center
            )

            if (lastUser.isNotBlank()) {
                Spacer(Modifier.height(NovaSpacing.md))
                Text(
                    text = "You: $lastUser",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 2
                )
            }
            if (lastAssistant.isNotBlank()) {
                Spacer(Modifier.height(NovaSpacing.xs))
                Text(
                    text = lastAssistant,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.accent,
                    textAlign = TextAlign.Center,
                    maxLines = 2
                )
            }

            if (!hasApiKey) {
                Spacer(Modifier.height(NovaSpacing.xl))
                NovaButton(
                    text = "Open Settings",
                    onClick = onOpenSettings,
                    icon = Icons.Default.Settings
                )
            } else if (!hasMicPermission) {
                Spacer(Modifier.height(NovaSpacing.xl))
                NovaButton(
                    text = "Grant Microphone",
                    onClick = {
                        permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                    },
                    icon = Icons.Default.Mic
                )
            }
        }

        // Frosted bottom control row: Mute, Stop (large red-tinted), Close
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .clip(RoundedCornerShape(NovaRadii.pill))
                .background(colors.surfaceGlass)
                .border(BorderStroke(1.dp, colors.surfaceBorder), RoundedCornerShape(NovaRadii.pill))
                .padding(horizontal = NovaSpacing.lg, vertical = NovaSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xl),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { VoiceSessionManager.toggleMute() },
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (muted) colors.warning.copy(alpha = 0.25f) else colors.surfaceRaised)
                    .testTag("voice_mute_button")
            ) {
                Icon(
                    imageVector = if (muted) Icons.Default.MicOff else Icons.Default.Mic,
                    contentDescription = if (muted) "Unmute microphone" else "Mute microphone",
                    tint = if (muted) colors.warning else colors.textPrimary
                )
            }

            IconButton(
                onClick = {
                    VoiceForegroundService.stop(context)
                    onClose()
                },
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(colors.error.copy(alpha = 0.26f))
                    .border(BorderStroke(1.5.dp, colors.error), CircleShape)
                    .testTag("voice_stop_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Stop,
                    contentDescription = "Stop voice session",
                    tint = colors.error,
                    modifier = Modifier.size(30.dp)
                )
            }

            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.surfaceRaised)
                    .testTag("voice_close_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = "Minimize voice mode",
                    tint = colors.textPrimary
                )
            }
        }
    }
}
