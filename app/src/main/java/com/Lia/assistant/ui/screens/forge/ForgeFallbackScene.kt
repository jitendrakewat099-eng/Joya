package com.Lia.assistant.ui.screens.forge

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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.Lia.assistant.forge.ForgePhase
import com.Lia.assistant.forge.ForgeUiState
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ForgeFallbackScene(
    state: ForgeUiState,
    modifier: Modifier = Modifier
) {
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current
    val spin = if (reducedMotion) {
        0f
    } else {
        val t = rememberInfiniteTransition(label = "forgeFallback")
        val v by t.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart),
            label = "spin"
        )
        v
    }
    val tint = if (state.phase == ForgePhase.FAILED) colors.error else colors.accent

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(
            Brush.verticalGradient(listOf(colors.backgroundGradientTop, colors.background))
        )
        val cx = size.width / 2f
        val cy = size.height * 0.42f
        val ringR = size.minDimension * 0.34f

        // Halo
        drawCircle(
            brush = Brush.radialGradient(
                listOf(tint.copy(alpha = 0.35f), colors.lotus.copy(alpha = 0.14f), Color.Transparent),
                center = Offset(cx, cy),
                radius = ringR * 1.4f
            ),
            radius = ringR * 1.4f,
            center = Offset(cx, cy)
        )

        // Stage arc
        drawArc(
            color = colors.textPrimary.copy(alpha = 0.16f),
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = Offset(cx - ringR, cy - ringR),
            size = Size(ringR * 2f, ringR * 2f),
            style = Stroke(width = 2.dp.toPx())
        )
        drawArc(
            color = tint,
            startAngle = -90f,
            sweepAngle = (state.progress * 360f).coerceAtLeast(18f),
            useCenter = false,
            topLeft = Offset(cx - ringR, cy - ringR),
            size = Size(ringR * 2f, ringR * 2f),
            style = Stroke(width = 3.5.dp.toPx())
        )

        // 6 stage nodes
        repeat(6) { idx ->
            val a = Math.toRadians((-90.0 + idx * 60.0))
            val nx = cx + (cos(a) * ringR).toFloat()
            val ny = cy + (sin(a) * ringR).toFloat()
            drawCircle(
                color = if (idx <= state.stage.index) tint else colors.textTertiary.copy(alpha = 0.35f),
                radius = if (idx <= state.stage.index) 6.dp.toPx() else 4.dp.toPx(),
                center = Offset(nx, ny)
            )
        }

        // Core sphere
        val coreR = size.minDimension * 0.13f
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color.White.copy(alpha = 0.9f), tint, colors.lotus),
                center = Offset(cx - coreR * 0.25f, cy - coreR * 0.25f),
                radius = coreR * 1.4f
            ),
            radius = coreR,
            center = Offset(cx, cy)
        )

        // Orbiting sparks
        repeat(10) { i ->
            val ang = (spin * (if (i % 2 == 0) 1f else -1f) + i * 36f) * (PI / 180.0)
            val px = cx + (cos(ang) * ringR * 0.72f).toFloat()
            val py = cy + (sin(ang) * ringR * 0.38f).toFloat()
            drawCircle(
                color = (if (i % 2 == 0) colors.lagoon else colors.accent).copy(alpha = 0.78f),
                radius = 3.dp.toPx(),
                center = Offset(px, py)
            )
        }
    }
}
