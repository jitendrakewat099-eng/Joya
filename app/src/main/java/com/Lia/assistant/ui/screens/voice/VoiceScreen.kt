package com.Lia.assistant.ui.screens.voice

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Emergency
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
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
import com.Lia.assistant.ui.components.NovaVoiceRingVisualizer
import com.Lia.assistant.ui.fx.LiaOrb3D
import com.Lia.assistant.ui.fx.ZoyaAuraState
import com.Lia.assistant.ui.fx.ZoyaOverlayScaffold
import com.Lia.assistant.ui.theme.InstrumentSerifFamily
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import com.Lia.assistant.ui.theme.NovaRadii
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.ui.theme.depthSurface
import com.Lia.assistant.ui.theme.nightSky
import com.Lia.assistant.ui.theme.rememberDeviceTilt
import com.Lia.assistant.voice.AppLockPolicyController
import com.Lia.assistant.voice.LiveCameraController
import com.Lia.assistant.voice.NetworkResilience
import com.Lia.assistant.voice.OfflineMessageQueue
import com.Lia.assistant.voice.OfflineSearchQueue
import com.Lia.assistant.voice.VoiceForegroundService
import com.Lia.assistant.voice.VoiceSessionManager
import kotlinx.coroutines.delay

/**
 * Full-bleed night-sky voice stage with 70% width 3D pearl orb, speaking-only 48-bar ring,
 * 28-color edge glow border, and frosted bottom control row.
 */
@Composable
fun VoiceScreen(
    appState: NovaAppState,
    onClose: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalNovaColors.current

    val orbState by VoiceSessionManager.state.collectAsStateWithLifecycle()
    val amplitude by VoiceSessionManager.amplitude.collectAsStateWithLifecycle()
    val muted by VoiceSessionManager.muted.collectAsStateWithLifecycle()
    val isReconnectingSilently by VoiceSessionManager.isReconnectingSilently.collectAsStateWithLifecycle()
    val showQuietConnectingDot by VoiceSessionManager.showQuietConnectingDot.collectAsStateWithLifecycle()
    val lowBandwidthActive by VoiceSessionManager.lowBandwidthActive.collectAsStateWithLifecycle()
    val lastReply by VoiceSessionManager.lastAssistantTranscript.collectAsStateWithLifecycle()
    val cameraOn by LiveCameraController.isCameraOn.collectAsStateWithLifecycle()
    val userPausedCamera by LiveCameraController.userPausedCamera.collectAsStateWithLifecycle()
    var feedbackRecordedFor by remember { mutableStateOf("") }
    val reducedMotion = LocalNovaReducedMotion.current
    val tilt by rememberDeviceTilt(enabled = !reducedMotion)

    val lifecycleOwner = LocalLifecycleOwner.current
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasCameraPermission by remember {
        mutableStateOf(LiveCameraController.hasPermission(context))
    }
    var hasApiKey by remember { mutableStateOf(ApiKeyStore.hasKey(context)) }
    var signalBars by remember { mutableStateOf(NetworkResilience.signalBars(context)) }
    var isOfflineQueued by remember {
        mutableStateOf(
            OfflineMessageQueue.pendingCount(context) + OfflineSearchQueue.pendingCount(context) > 0
        )
    }
    var isLocked by remember { mutableStateOf(AppLockPolicyController.isSensitiveLockActive(context)) }

    LaunchedEffect(context) {
        while (true) {
            signalBars = NetworkResilience.signalBars(context)
            isOfflineQueued = OfflineMessageQueue.pendingCount(context) +
                OfflineSearchQueue.pendingCount(context) > 0
            isLocked = AppLockPolicyController.isSensitiveLockActive(context)
            delay(3_000L)
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasApiKey = ApiKeyStore.hasKey(context)
                hasMicPermission = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                hasCameraPermission = LiveCameraController.hasPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted || LiveCameraController.hasPermission(context)
        if (hasCameraPermission && hasMicPermission && ApiKeyStore.hasKey(context)) {
            VoiceForegroundService.start(context)
            VoiceSessionManager.ensureCameraStarted(context)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val micGranted = grants[Manifest.permission.RECORD_AUDIO] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        hasMicPermission = micGranted
        hasCameraPermission = grants[Manifest.permission.CAMERA] == true ||
            LiveCameraController.hasPermission(context)
        if (micGranted && ApiKeyStore.hasKey(context)) {
            VoiceForegroundService.start(context)
            if (hasCameraPermission) {
                VoiceSessionManager.ensureCameraStarted(context)
            }
        }
    }

    LaunchedEffect(hasApiKey, hasMicPermission) {
        if (!hasApiKey) return@LaunchedEffect
        if (hasMicPermission) {
            VoiceForegroundService.start(context)
            if (hasCameraPermission) {
                VoiceSessionManager.ensureCameraStarted(context)
            }
        } else {
            val perms = buildList {
                add(Manifest.permission.RECORD_AUDIO)
                add(Manifest.permission.CAMERA)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }.toTypedArray()
            permissionLauncher.launch(perms)
        }
    }

    val isUnavailable = !hasApiKey || !hasMicPermission
    val effectiveOrbState = if (isUnavailable) NovaOrbState.ERROR else orbState
    val assistantName = appState.assistantName.ifBlank { com.Lia.assistant.data.AssistantBrand.NAME }

    val ringColor by animateColorAsState(
        targetValue = when {
            isUnavailable || orbState == NovaOrbState.ERROR -> colors.error
            muted -> colors.warning
            orbState == NovaOrbState.LISTENING -> colors.lagoon
            orbState == NovaOrbState.SPEAKING -> colors.accent
            orbState == NovaOrbState.THINKING -> colors.lotus
            else -> colors.edgeViolet
        },
        animationSpec = tween(360),
        label = "voiceRingColor"
    )

    val statusText = when {
        !hasApiKey -> "Add your Gemini API key"
        !hasMicPermission -> "Microphone permission needed"
        muted -> "Microphone is muted"
        isReconnectingSilently -> "$assistantName is listening..."
        orbState == NovaOrbState.SPEAKING -> "$assistantName is speaking..."
        orbState == NovaOrbState.LISTENING -> "$assistantName is listening..."
        orbState == NovaOrbState.THINKING -> "$assistantName is thinking..."
        orbState == NovaOrbState.CONNECTING -> "Connecting..."
        orbState == NovaOrbState.ERROR -> "Connection paused"
        else -> "Ready to listen"
    }

    val cameraActiveVisual = hasCameraPermission && cameraOn && !userPausedCamera

    val auraState = when {
        isOfflineQueued || signalBars == 0 -> ZoyaAuraState.OFFLINE_QUEUED
        orbState == NovaOrbState.SPEAKING -> ZoyaAuraState.SPEAKING
        orbState == NovaOrbState.LISTENING ||
            orbState == NovaOrbState.CONNECTING ||
            orbState == NovaOrbState.THINKING -> ZoyaAuraState.LISTENING
        else -> ZoyaAuraState.IDLE
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .nightSky(ambientTint = ringColor, tiltX = tilt.x, tiltY = tilt.y)
    ) {
        ZoyaOverlayScaffold(
            auraState = auraState,
            signalBars = signalBars,
            isOfflineQueued = isOfflineQueued,
            isLocked = isLocked,
            assistantLabel = assistantName,
            transparentCanvas = true
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = NovaSpacing.sm, vertical = NovaSpacing.md)
            ) {
                val orbSize = (maxWidth * 0.70f).coerceIn(220.dp, 320.dp)

                // Layer 3: Centered 3D pearl orb + speaking-only 48-bar ring
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(bottom = 84.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .size(orbSize * 1.18f)
                            .graphicsLayer {
                                if (!reducedMotion) {
                                    translationX = tilt.x * 10.dp.toPx()
                                    translationY = tilt.y * 8.dp.toPx()
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (orbState == NovaOrbState.SPEAKING && !isUnavailable) {
                            NovaVoiceRingVisualizer(
                                amplitude = if (muted) 0f else amplitude,
                                color = ringColor,
                                bars = 48,
                                modifier = Modifier.size(orbSize * 1.18f)
                            )
                        }

                        LiaOrb3D(
                            state = effectiveOrbState,
                            size = orbSize,
                            amplitude = if (muted || isUnavailable) 0f else amplitude,
                            style = appState.orbStyle,
                            assistantName = assistantName,
                            modifier = Modifier.graphicsLayer {
                                alpha = if (isUnavailable) 0.56f else 1f
                            }
                        )
                    }

                    Spacer(Modifier.height(NovaSpacing.md))

                    Text(
                        text = statusText,
                        fontFamily = InstrumentSerifFamily,
                        fontStyle = FontStyle.Italic,
                        style = MaterialTheme.typography.headlineMedium,
                        color = if (isUnavailable || orbState == NovaOrbState.ERROR) {
                            colors.error
                        } else {
                            colors.textPrimary
                        },
                        textAlign = TextAlign.Center
                    )

                    if (lowBandwidthActive && !isUnavailable) {
                        Spacer(Modifier.height(NovaSpacing.xs))
                        Text(
                            text = "धीमा नेट मोड (1–2 टावर) • आवाज़ सुरक्षित",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.warning,
                            modifier = Modifier
                                .clip(RoundedCornerShape(NovaRadii.pill))
                                .background(colors.warning.copy(alpha = 0.14f))
                                .border(BorderStroke(1.dp, colors.warning.copy(alpha = 0.4f)), RoundedCornerShape(NovaRadii.pill))
                                .padding(horizontal = NovaSpacing.md, vertical = 6.dp)
                                .testTag("voice_low_bandwidth_badge")
                        )
                    }

                    if (showQuietConnectingDot && !isUnavailable) {
                        Spacer(Modifier.height(NovaSpacing.xs))
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(colors.lagoon.copy(alpha = 0.72f))
                                .testTag("voice_quiet_reconnect_dot")
                        )
                    }

                    if (!hasApiKey) {
                        Spacer(Modifier.height(NovaSpacing.lg))
                        NovaButton(
                            text = "Settings",
                            onClick = onOpenSettings,
                            icon = Icons.Default.Settings,
                            testTag = "voice_settings_button"
                        )
                    } else if (!hasMicPermission) {
                        Spacer(Modifier.height(NovaSpacing.lg))
                        NovaButton(
                            text = "Allow Mic",
                            onClick = {
                                permissionLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.RECORD_AUDIO,
                                        Manifest.permission.CAMERA
                                    )
                                )
                            },
                            icon = Icons.Default.Mic,
                            testTag = "voice_allow_mic_button"
                        )
                    } else if (lastReply.isNotBlank()) {
                        Spacer(Modifier.height(NovaSpacing.sm))
                        Text(
                            text = lastReply.take(180),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                            textAlign = TextAlign.Center,
                            maxLines = 4,
                            modifier = Modifier
                                .padding(horizontal = NovaSpacing.md)
                                .testTag("voice_large_caption_text")
                        )
                        Spacer(Modifier.height(NovaSpacing.xs))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { VoiceSessionManager.repeatLastReply(context) },
                                modifier = Modifier.testTag("voice_repeat_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Replay,
                                    contentDescription = "Repeat last reply",
                                    tint = colors.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    com.Lia.assistant.core.ResponseFeedbackStore.record(context, true, lastReply)
                                    feedbackRecordedFor = "up:$lastReply"
                                },
                                modifier = Modifier.testTag("voice_thumb_up_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ThumbUp,
                                    contentDescription = "Helpful reply",
                                    tint = if (feedbackRecordedFor == "up:$lastReply") colors.success else colors.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    com.Lia.assistant.core.ResponseFeedbackStore.record(context, false, lastReply)
                                    feedbackRecordedFor = "down:$lastReply"
                                },
                                modifier = Modifier.testTag("voice_thumb_down_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ThumbDown,
                                    contentDescription = "Needs improvement",
                                    tint = if (feedbackRecordedFor == "down:$lastReply") colors.warning else colors.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            if (appState.emergencyContactNumber.isNotBlank()) {
                                IconButton(
                                    onClick = {
                                        com.Lia.assistant.action.CommIntents.placeCallOrDial(
                                            context,
                                            appState.emergencyContactNumber
                                        )
                                    },
                                    modifier = Modifier.testTag("voice_emergency_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Emergency,
                                        contentDescription = "Call emergency contact",
                                        tint = colors.error,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Layer 4: Frosted bottom control bar: Mute, Camera, Stop, Close
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .depthSurface(RoundedCornerShape(NovaRadii.pill), elevation = 12.dp)
                        .clip(RoundedCornerShape(NovaRadii.pill))
                        .background(colors.surfaceGlass)
                        .border(
                            BorderStroke(1.dp, colors.surfaceBorder),
                            RoundedCornerShape(NovaRadii.pill)
                        )
                        .padding(horizontal = NovaSpacing.lg, vertical = NovaSpacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(NovaSpacing.md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { VoiceSessionManager.toggleMute() },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (muted) colors.warning.copy(alpha = 0.22f) else colors.surfaceRaised)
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
                            if (!hasCameraPermission) {
                                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                            } else {
                                VoiceSessionManager.toggleCamera(context)
                            }
                        },
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (cameraActiveVisual) colors.surfaceRaised else colors.warning.copy(alpha = 0.22f))
                            .testTag("voice_camera_button")
                    ) {
                        Icon(
                            imageVector = if (cameraActiveVisual) Icons.Default.Videocam else Icons.Default.VideocamOff,
                            contentDescription = if (cameraActiveVisual) "Turn camera off" else "Turn camera on",
                            tint = if (cameraActiveVisual) colors.textPrimary else colors.warning
                        )
                    }

                    IconButton(
                        onClick = {
                            if (appState.wakeWordEnabled) {
                                VoiceForegroundService.returnToStandby(context)
                            } else {
                                VoiceForegroundService.stop(context)
                            }
                            onClose()
                        },
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(colors.error.copy(alpha = 0.18f))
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
                            contentDescription = "Close voice screen",
                            tint = colors.textPrimary
                        )
                    }
                }
            }
        }
    }
}
