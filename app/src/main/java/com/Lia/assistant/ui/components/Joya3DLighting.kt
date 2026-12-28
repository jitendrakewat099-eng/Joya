package com.Lia.assistant.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.voice.VoiceSessionManager
import com.Lia.assistant.voice.ZoyaGlowController
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Reactive controller so toggling 3D Ambient Lighting inside Joya Power Hub updates
 * the live perimeter overlay in MainActivity immediately.
 */
object Joya3DLightingController {
    private val _enabled = kotlinx.coroutines.flow.MutableStateFlow(true)
    val enabled: kotlinx.coroutines.flow.StateFlow<Boolean> = _enabled

    fun setEnabled(value: Boolean) {
        _enabled.value = value
    }
}

private fun orbEventIsAlert(glow: com.Lia.assistant.voice.ZoyaGlowColor): Boolean =
    glow.id != com.Lia.assistant.voice.ZoyaGlowPalette.IDLE.id

/**
 * Hardware-accelerated 3D luminous perimeter aurora glow.
 * Purely visual and pointer-passthrough so it never intercepts touches.
 */
@Composable
fun Joya3DAmbientGlowOverlay(
    enabled: Boolean,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val liveEnabled by Joya3DLightingController.enabled.collectAsStateWithLifecycle()
    if (!enabled || !liveEnabled) return
    val orbState by VoiceSessionManager.state.collectAsStateWithLifecycle()
    val glowEvent by ZoyaGlowController.activeGlow.collectAsStateWithLifecycle()

    val primaryColor = remember(orbState, glowEvent) {
        if (orbEventIsAlert(glowEvent)) {
            Color(glowEvent.colorArgb)
        } else {
            when (orbState) {
                NovaOrbState.LISTENING -> Color(0xFF00D4FF)
                NovaOrbState.SPEAKING -> Color(0xFFFF4DA6)
                NovaOrbState.THINKING -> Color(0xFF8B5CF6)
                NovaOrbState.CONNECTING -> Color(0xFF3B82F6)
                NovaOrbState.ERROR -> Color(0xFFFF5252)
                NovaOrbState.IDLE -> Color(0xFF4AA8FF)
            }
        }
    }
    val secondaryColor = remember(primaryColor) {
        when (primaryColor) {
            Color(0xFFFF4DA6) -> Color(0xFF60A5FA)
            Color(0xFF8B5CF6) -> Color(0xFF22D3EE)
            Color(0xFFFF5252) -> Color(0xFFFF9E44)
            else -> Color(0xFFA78BFA)
        }
    }

    val phase = if (reducedMotion) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "joya3dAurora")
        val animated by transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 5200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "joya3dPhase"
        )
        animated
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val pulse = 0.24f + 0.14f * ((sin(phase.toDouble()) + 1.0).toFloat() / 2f)
        val strokeOuter = (minOf(w, h) * 0.022f).coerceIn(6f, 22f)

        val ox1 = w * (0.5f + 0.42f * cos(phase.toDouble()).toFloat())
        val oy1 = h * (0.5f + 0.42f * sin(phase.toDouble()).toFloat())
        val ox2 = w - ox1
        val oy2 = h - oy1

        val rimBrush = Brush.linearGradient(
            colors = listOf(
                primaryColor.copy(alpha = pulse),
                secondaryColor.copy(alpha = pulse * 0.85f),
                primaryColor.copy(alpha = pulse * 0.55f),
                secondaryColor.copy(alpha = pulse)
            ),
            start = Offset(ox1, oy1),
            end = Offset(ox2, oy2)
        )

        // Outer soft luminous edge aura
        drawRoundRect(
            brush = rimBrush,
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(64f, 64f),
            style = Stroke(width = strokeOuter * 1.9f)
        )
        // Inner crisp specular glass edge
        drawRoundRect(
            brush = rimBrush,
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(58f, 58f),
            style = Stroke(width = strokeOuter * 0.48f)
        )

        // Orbiting 3D corner lens flares
        val topFlare = Offset(w * (0.5f + 0.38f * cos(phase.toDouble()).toFloat()), 0f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(primaryColor.copy(alpha = pulse * 0.9f), Color.Transparent),
                center = topFlare,
                radius = w * 0.42f
            ),
            radius = w * 0.42f,
            center = topFlare
        )
        val bottomFlare = Offset(w * (0.5f - 0.38f * cos(phase.toDouble()).toFloat()), h)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(secondaryColor.copy(alpha = pulse * 0.78f), Color.Transparent),
                center = bottomFlare,
                radius = w * 0.40f
            ),
            radius = w * 0.40f,
            center = bottomFlare
        )
    }
}

enum class PatternPadStatus {
    IDLE,
    SUCCESS,
    ERROR
}

/**
 * Interactive 3x3 3D glowing constellation pattern lock pad.
 */
@Composable
fun Joya3DPatternPad(
    status: PatternPadStatus = PatternPadStatus.IDLE,
    onPatternComplete: (List<Int>) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val selected = remember { mutableStateListOf<Int>() }
    var dragPos by remember { mutableStateOf<Offset?>(null) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val lineColor = when (status) {
        PatternPadStatus.SUCCESS -> Color(0xFF10B981)
        PatternPadStatus.ERROR -> Color(0xFFFF4D4F)
        PatternPadStatus.IDLE -> Color(0xFF38BDF8)
    }
    val glowColor = when (status) {
        PatternPadStatus.SUCCESS -> Color(0xFF34D399)
        PatternPadStatus.ERROR -> Color(0xFFFF7875)
        PatternPadStatus.IDLE -> Color(0xFF818CF8)
    }

    fun nodeCenter(index: Int, size: IntSize): Offset {
        val col = index % 3
        val row = index / 3
        val stepX = size.width / 3f
        val stepY = size.height / 3f
        return Offset(stepX * col + stepX / 2f, stepY * row + stepY / 2f)
    }

    fun hitNode(pos: Offset, size: IntSize): Int? {
        val radius = minOf(size.width, size.height) / 6.8f
        for (i in 0..8) {
            val c = nodeCenter(i, size)
            if (hypot(pos.x - c.x, pos.y - c.y) <= radius) return i
        }
        return null
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .onSizeChanged { canvasSize = it }
            .semantics { contentDescription = "3 by 3 glowing pattern lock pad" }
            .testTag("joya_3d_pattern_pad")
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { start ->
                        selected.clear()
                        dragPos = start
                        hitNode(start, canvasSize)?.let { idx ->
                            selected.add(idx)
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    },
                    onDrag = { change, _ ->
                        val p = change.position
                        dragPos = p
                        hitNode(p, canvasSize)?.let { idx ->
                            if (idx !in selected) {
                                selected.add(idx)
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        }
                    },
                    onDragEnd = {
                        dragPos = null
                        if (selected.isNotEmpty()) {
                            val snapshot = selected.toList()
                            onPatternComplete(snapshot)
                            selected.clear()
                        }
                    },
                    onDragCancel = {
                        dragPos = null
                        selected.clear()
                    }
                )
            }
    ) {
        if (canvasSize.width == 0 || canvasSize.height == 0) return@Canvas
        val nodeR = minOf(size.width, size.height) / 14.5f

        // Glowing 3D laser connections
        for (i in 0 until selected.size - 1) {
            val p1 = nodeCenter(selected[i], canvasSize)
            val p2 = nodeCenter(selected[i + 1], canvasSize)
            drawLine(
                color = glowColor.copy(alpha = 0.32f),
                start = p1,
                end = p2,
                strokeWidth = nodeR * 1.15f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = lineColor,
                start = p1,
                end = p2,
                strokeWidth = nodeR * 0.42f,
                cap = StrokeCap.Round
            )
        }
        val activeDrag = dragPos
        if (selected.isNotEmpty() && activeDrag != null) {
            val last = nodeCenter(selected.last(), canvasSize)
            drawLine(
                color = lineColor.copy(alpha = 0.65f),
                start = last,
                end = activeDrag,
                strokeWidth = nodeR * 0.34f,
                cap = StrokeCap.Round
            )
        }

        // 3D specular sphere nodes
        for (i in 0..8) {
            val center = nodeCenter(i, canvasSize)
            val isSelected = i in selected

            // Outer breathing halo
            if (isSelected) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(lineColor.copy(alpha = 0.48f), Color.Transparent),
                        center = center,
                        radius = nodeR * 2.55f
                    ),
                    radius = nodeR * 2.55f,
                    center = center
                )
                drawCircle(
                    color = lineColor.copy(alpha = 0.65f),
                    radius = nodeR * 1.45f,
                    center = center,
                    style = Stroke(width = 3.5f)
                )
            } else {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF94B8E8).copy(alpha = 0.25f), Color.Transparent),
                        center = center,
                        radius = nodeR * 1.9f
                    ),
                    radius = nodeR * 1.9f,
                    center = center
                )
                drawCircle(
                    color = Color.White.copy(alpha = 0.35f),
                    radius = nodeR * 1.15f,
                    center = center,
                    style = Stroke(width = 2.5f)
                )
            }

            // 3D glossy core sphere
            drawCircle(
                brush = Brush.radialGradient(
                    colors = if (isSelected) {
                        listOf(Color.White, lineColor, glowColor)
                    } else {
                        listOf(Color.White.copy(alpha = 0.9f), Color(0xFF5D7AA3).copy(alpha = 0.72f))
                    },
                    center = center - Offset(nodeR * 0.28f, nodeR * 0.28f),
                    radius = nodeR * 1.1f
                ),
                radius = if (isSelected) nodeR * 0.85f else nodeR * 0.56f,
                center = center
            )
        }
    }
}
