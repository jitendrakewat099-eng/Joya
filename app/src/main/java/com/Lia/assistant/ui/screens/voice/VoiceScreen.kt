package com.Lia.assistant.ui.screens.voice

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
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
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaRadii
import com.Lia.assistant.ui.theme.NovaSpacing
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.Lia.assistant.ui.fx.ZoyaAuraState
import com.Lia.assistant.ui.fx.ZoyaOverlayScaffold
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import com.Lia.assistant.voice.AppLockPolicyController
import com.Lia.assistant.voice.LiveCameraController
import com.Lia.assistant.voice.NetworkResilience
import com.Lia.assistant.voice.OfflineMessageQueue
import com.Lia.assistant.voice.OfflineSearchQueue
import com.Lia.assistant.voice.VoiceForegroundService
import com.Lia.assistant.voice.VoiceSessionManager
import kotlinx.coroutines.delay

/**
 * Clean, high-clarity voice screen with animated glowing edge aura and central luminous ring.
 * No cluttering static photo pasted over the voice UI.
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
    val cameraOn by LiveCameraController.isCameraOn.collectAsStateWithLifecycle()
    val userPausedCamera by LiveCameraController.userPausedCamera.collectAsStateWithLifecycle()
    val reducedMotion = LocalNovaReducedMotion.current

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

    val ringColor by animateColorAsState(
        targetValue = when {
            !hasApiKey || !hasMicPermission || orbState == NovaOrbState.ERROR -> colors.error
            muted -> colors.warning
            orbState == NovaOrbState.LISTENING -> colors.lagoon
            orbState == NovaOrbState.SPEAKING -> colors.edgePink
            else -> colors.edgeViolet
        },
        animationSpec = tween(360),
        label = "voiceRingColor"
    )
    val haloPulse = if (reducedMotion) {
        0.65f
    } else {
        val inf = rememberInfiniteTransition(label = "voiceHalo")
        val p by inf.animateFloat(
            initialValue = 0.45f,
            targetValue = 0.92f,
            animationSpec = infiniteRepeatable(tween(2000), RepeatMode.Reverse),
            label = "voiceHaloAlpha"
        )
        p
    }
    val cameraActiveVisual = hasCameraPermission && cameraOn && !userPausedCamera

    val auraState = when {
        isOfflineQueued || signalBars == 0 -> ZoyaAuraState.OFFLINE_QUEUED
        orbState == NovaOrbState.SPEAKING -> ZoyaAuraState.SPEAKING
        orbState == NovaOrbState.LISTENING || orbState == NovaOrbState.CONNECTING || orbState == NovaOrbState.THINKING ->
            ZoyaAuraState.LISTENING
        else -> ZoyaAuraState.IDLE
    }

    ZoyaOverlayScaffold(
        auraState = auraState,
        signalBars = signalBars,
        isOfflineQueued = isOfflineQueued,
        isLocked = isLocked,
        assistantLabel = appState.assistantName.ifBlank { "Zoya" }
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = NovaSpacing.sm, vertical = NovaSpacing.md)
        ) {
        // Luminous glowing ring & high-clarity central mic button
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier.size(220.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val glowStrength = (haloPulse * 0.65f + amplitude.coerceIn(0f, 1f) * 0.35f).coerceIn(0.35f, 1f)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                ringColor.copy(alpha = 0.48f * glowStrength),
                                colors.edgeViolet.copy(alpha = 0.22f * glowStrength),
                                Color.Transparent
                            )
                        ),
                        radius = size.minDimension * (0.42f + 0.08f * glowStrength)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(144.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    colors.surfaceRaised,
                                    colors.background
                                )
                            )
                        )
                        .border(
                            BorderStroke(
                                2.5.dp,
                                Brush.linearGradient(listOf(ringColor, colors.edgeViolet, colors.edgePink))
                            ),
                            CircleShape
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (muted) Icons.Default.MicOff else Icons.Default.Mic,
                        contentDescription = if (muted) "Microphone muted" else "${appState.assistantName} voice active",
                        tint = if (!hasApiKey || !hasMicPermission || orbState == NovaOrbState.ERROR) {
                            colors.error
                        } else {
                            colors.textPrimary
                        },
                        modifier = Modifier.size(48.dp)
                    )
                }
            }

            if (!hasApiKey) {
                Spacer(Modifier.height(NovaSpacing.xl))
                NovaButton(
                    text = "Settings",
                    onClick = onOpenSettings,
                    icon = Icons.Default.Settings
                )
            } else if (!hasMicPermission) {
                Spacer(Modifier.height(NovaSpacing.xl))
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
                    icon = Icons.Default.Mic
                )
            }
        }

        // Plain bottom control bar: Mute, Camera, Stop, Close
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .clip(RoundedCornerShape(NovaRadii.pill))
                .background(colors.surfaceRaised)
                .border(BorderStroke(1.dp, colors.surfaceBorder), RoundedCornerShape(NovaRadii.pill))
                .padding(horizontal = NovaSpacing.lg, vertical = NovaSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { VoiceSessionManager.toggleMute() },
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (muted) colors.warning.copy(alpha = 0.22f) else colors.surface)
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
                    .background(if (cameraActiveVisual) colors.surface else colors.warning.copy(alpha = 0.22f))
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
                    VoiceForegroundService.stop(context)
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
                    .background(colors.surface)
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
