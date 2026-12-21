package com.Lia.assistant.ui.fx

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion

@Composable
fun ListeningEdgeGlowBorder(
    state: NovaOrbState,
    active: Boolean,
    amplitude: Float = 0f,
    modifier: Modifier = Modifier
) {
    if (!active && state != NovaOrbState.ERROR) return
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current
    val targetColor = when (state) {
        NovaOrbState.SPEAKING -> colors.edgePink
        NovaOrbState.ERROR -> colors.edgeRed
        else -> colors.edgeViolet
    }
    val glowColor by animateColorAsState(targetColor, tween(300), label = "edgeGlowColor")

    val pulse = if (reducedMotion) {
        0.7f
    } else {
        val transition = rememberInfiniteTransition(label = "edgePulse")
        val v by transition.animateFloat(
            initialValue = 0.50f,
            targetValue = 0.92f,
            animationSpec = infiniteRepeatable(tween(1500), RepeatMode.Reverse),
            label = "alpha"
        )
        v
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val strokePx = 26.dp.toPx()
        val alphaBoost = (pulse + amplitude.coerceIn(0f, 1f) * 0.25f).coerceIn(0.3f, 1f)
        // Outer crisp neon edge
        drawRect(
            color = glowColor.copy(alpha = alphaBoost * 0.85f),
            style = Stroke(width = 4.dp.toPx())
        )
        // Soft inner wash along each edge
        drawRect(
            brush = Brush.verticalGradient(
                0f to glowColor.copy(alpha = alphaBoost * 0.48f),
                0.08f to Color.Transparent,
                0.92f to Color.Transparent,
                1f to glowColor.copy(alpha = alphaBoost * 0.48f)
            )
        )
        drawRect(
            brush = Brush.horizontalGradient(
                0f to glowColor.copy(alpha = alphaBoost * 0.48f),
                0.08f to Color.Transparent,
                0.92f to Color.Transparent,
                1f to glowColor.copy(alpha = alphaBoost * 0.48f)
            )
        )
        // Extra halo border stroke
        drawRect(
            color = glowColor.copy(alpha = alphaBoost * 0.16f),
            style = Stroke(width = strokePx)
        )
    }
}

@Composable
fun ListeningEdgeGlowDialogHost(
    state: NovaOrbState,
    active: Boolean,
    amplitude: Float = 0f
) {
    if (!active) return
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        ListeningEdgeGlowBorder(state = state, active = true, amplitude = amplitude)
    }
}
