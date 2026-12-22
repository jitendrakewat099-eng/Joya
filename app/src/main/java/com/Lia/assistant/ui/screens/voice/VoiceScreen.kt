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
import com.Lia.assistant.voice.LiveCameraController
import com.Lia.assistant.voice.VoiceForegroundService
import com.Lia.assistant.voice.VoiceSessionManager

/**
 * Clean, plain voice screen with zero text overlay and zero glow/lighting effects.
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
    val muted by VoiceSessionManager.muted.collectAsStateWithLifecycle()
    val cameraOn by LiveCameraController.isCameraOn.collectAsStateWithLifecycle()
    val userPausedCamera by LiveCameraController.userPausedCamera.collectAsStateWithLifecycle()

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

    val ringColor = when {
        !hasApiKey || !hasMicPermission || orbState == NovaOrbState.ERROR -> colors.error
        muted -> colors.warning
        else -> colors.surfaceBorder
    }
    val cameraActiveVisual = hasCameraPermission && cameraOn && !userPausedCamera

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(NovaSpacing.xl)
    ) {
        // Plain, calm center mic circle with zero glow, zero animation shimmer, zero text
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .size(136.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceRaised)
                    .border(BorderStroke(1.5.dp, ringColor), CircleShape),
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
