package com.Lia.assistant.ui.fx

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import com.Lia.assistant.voice.ZoyaGlowController
import com.Lia.assistant.voice.ZoyaGlowPalette
import kotlin.math.cos
import kotlin.math.sin

/**
 * Animated glowing edge / ambient light aura around the screen borders,
 * reacting smoothly to Zoya's 28-color alert palette, voice state, and audio amplitude.
 */
@Composable
fun ListeningEdgeGlowBorder(
    state: NovaOrbState,
    active: Boolean,
    amplitude: Float = 0f,
    modifier: Modifier = Modifier
) {
    if (!active) return
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current
    val activeGlow by ZoyaGlowController.activeGlow.collectAsStateWithLifecycle()

    val primaryColor by animateColorAsState(
        targetValue = when {
            activeGlow.id != ZoyaGlowPalette.IDLE.id -> Color(activeGlow.colorArgb)
            state == NovaOrbState.LISTENING -> Color(ZoyaGlowPalette.byAlert("touch_start_listening").colorArgb)
            state == NovaOrbState.SPEAKING -> Color(ZoyaGlowPalette.byAlert("voice_transcription").colorArgb)
            state == NovaOrbState.THINKING -> Color(ZoyaGlowPalette.byAlert("screen_tap").colorArgb)
            state == NovaOrbState.CONNECTING -> Color(ZoyaGlowPalette.byAlert("wake_word_zoya").colorArgb)
            state == NovaOrbState.ERROR -> Color(ZoyaGlowPalette.byAlert("critical_alert").colorArgb)
            else -> colors.edgeViolet
        },
        animationSpec = tween(420),
        label = "edgePrimary"
    )
    val secondaryColor by animateColorAsState(
        targetValue = when {
            activeGlow.id in setOf(9, 16, 27) -> Color(ZoyaGlowPalette.byAlert("good_morning_mode").colorArgb)
            state == NovaOrbState.LISTENING -> Color(ZoyaGlowPalette.byAlert("wake_word_zoya").colorArgb)
            state == NovaOrbState.SPEAKING -> Color(ZoyaGlowPalette.byAlert("instagram_dm").colorArgb)
            state == NovaOrbState.THINKING -> Color(ZoyaGlowPalette.byAlert("note_saved").colorArgb)
            state == NovaOrbState.CONNECTING -> Color(ZoyaGlowPalette.byAlert("touch_start_listening").colorArgb)
            state == NovaOrbState.ERROR -> Color(ZoyaGlowPalette.byAlert("alarm_reminder").colorArgb)
            else -> colors.edgePink
        },
        animationSpec = tween(420),
        label = "edgeSecondary"
    )

    val phase = if (reducedMotion) {
        0f
    } else {
        val infinite = rememberInfiniteTransition(label = "edgeAura")
        val p by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 6.2831855f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "edgePhase"
        )
        p
    }

    val pulse = if (reducedMotion) {
        0.7f
    } else {
        val infinite = rememberInfiniteTransition(label = "edgePulse")
        val v by infinite.animateFloat(
            initialValue = 0.52f,
            targetValue = 0.94f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1900),
                repeatMode = RepeatMode.Reverse
            ),
            label = "edgePulseVal"
        )
        v
    }

    val boosted = (amplitude.coerceIn(0f, 1f) * 0.35f + pulse * 0.65f).coerceIn(0.35f, 1f)

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val cornerPx = 32.dp.toPx()

        // Rotating sweep-like offset for organic traveling edge light
        val startOffset = Offset(
            x = w * (0.5f + 0.5f * cos(phase)),
            y = h * (0.5f + 0.5f * sin(phase))
        )
        val endOffset = Offset(
            x = w * (0.5f - 0.5f * cos(phase)),
            y = h * (0.5f - 0.5f * sin(phase))
        )

        val borderBrush = Brush.linearGradient(
            colors = listOf(
                primaryColor.copy(alpha = 0.95f * boosted),
                secondaryColor.copy(alpha = 0.88f * boosted),
                primaryColor.copy(alpha = 0.65f * boosted),
                secondaryColor.copy(alpha = 0.95f * boosted)
            ),
            start = startOffset,
            end = endOffset
        )

        // Outer soft ambient bloom around screen edges
        drawRoundRect(
            brush = borderBrush,
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = CornerRadius(cornerPx, cornerPx),
            style = Stroke(width = (18.dp + (amplitude * 10f).dp).toPx()),
            alpha = 0.22f * boosted
        )

        // Mid-layer luminous halo
        drawRoundRect(
            brush = borderBrush,
            topLeft = Offset(2.dp.toPx(), 2.dp.toPx()),
            size = Size((w - 4.dp.toPx()).coerceAtLeast(0f), (h - 4.dp.toPx()).coerceAtLeast(0f)),
            cornerRadius = CornerRadius(cornerPx, cornerPx),
            style = Stroke(width = 7.dp.toPx()),
            alpha = 0.42f * boosted
        )

        // Crisp inner glowing ring border
        drawRoundRect(
            brush = borderBrush,
            topLeft = Offset(1.5.dp.toPx(), 1.5.dp.toPx()),
            size = Size((w - 3.dp.toPx()).coerceAtLeast(0f), (h - 3.dp.toPx()).coerceAtLeast(0f)),
            cornerRadius = CornerRadius(cornerPx, cornerPx),
            style = Stroke(width = 2.4.dp.toPx()),
            alpha = 0.95f
        )

        // Subtle side/corner edge gradients so light melts softly inward
        val edgeGlowWidth = 28.dp.toPx()
        drawRect(
            brush = Brush.horizontalGradient(
                0f to primaryColor.copy(alpha = 0.22f * boosted),
                1f to Color.Transparent,
                endX = edgeGlowWidth
            ),
            size = Size(edgeGlowWidth, h)
        )
        drawRect(
            brush = Brush.horizontalGradient(
                0f to Color.Transparent,
                1f to secondaryColor.copy(alpha = 0.22f * boosted),
                startX = (w - edgeGlowWidth).coerceAtLeast(0f),
                endX = w
            ),
            topLeft = Offset((w - edgeGlowWidth).coerceAtLeast(0f), 0f),
            size = Size(edgeGlowWidth, h)
        )
    }
}

@Composable
fun ListeningEdgeGlowDialogHost(
    state: NovaOrbState,
    active: Boolean,
    amplitude: Float = 0f
) {
    ListeningEdgeGlowBorder(
        state = state,
        active = active,
        amplitude = amplitude
    )
}
