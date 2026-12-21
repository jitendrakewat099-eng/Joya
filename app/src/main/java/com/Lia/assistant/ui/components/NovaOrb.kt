package com.Lia.assistant.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.Lia.assistant.data.AssistantBrand
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.data.NovaOrbStyle
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

@Composable
fun NovaOrb(
    state: NovaOrbState,
    style: NovaOrbStyle = NovaOrbStyle.NOVA,
    size: Dp = 180.dp,
    amplitude: Float = 0f,
    assistantName: String = AssistantBrand.NAME,
    modifier: Modifier = Modifier
) {
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current

    val (coreColor, rimColor, haloColor) = when (state) {
        NovaOrbState.IDLE -> Triple(colors.lotus, colors.accent, colors.edgeViolet)
        NovaOrbState.LISTENING -> Triple(colors.lagoon, colors.textPrimary, colors.lagoon)
        NovaOrbState.THINKING -> Triple(colors.edgeViolet, colors.lagoon, colors.lotus)
        NovaOrbState.SPEAKING -> Triple(colors.accent, colors.lotus, colors.accentSecondary)
        NovaOrbState.CONNECTING -> Triple(colors.accentSecondary, colors.accent, colors.warning)
        NovaOrbState.ERROR -> Triple(colors.error, colors.error.copy(alpha = 0.5f), colors.error)
    }

    val spinDurationMs = when (state) {
        NovaOrbState.THINKING -> 2600
        NovaOrbState.CONNECTING -> 1100
        else -> 9000
    }

    val transition = rememberInfiniteTransition(label = "novaOrb")
    val breath by if (reducedMotion) {
        rememberStaticFloat(0f)
    } else {
        transition.animateFloat(
            initialValue = -1f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(2100), RepeatMode.Reverse),
            label = "breath"
        )
    }
    val rotation by if (reducedMotion) {
        rememberStaticFloat(0f)
    } else {
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                tween(spinDurationMs, easing = LinearEasing),
                RepeatMode.Restart
            ),
            label = "rotation"
        )
    }
    val ripple by if (reducedMotion) {
        rememberStaticFloat(0f)
    } else {
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(2200), RepeatMode.Restart),
            label = "ripple"
        )
    }

    Canvas(
        modifier = modifier
            .size(size)
            .semantics {
                contentDescription = "$assistantName status:${state.name.lowercase()}"
            }
    ) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val center = Offset(cx, cy)
        val amp = amplitude.coerceIn(0f, 1f)
        val breathScale = 1f + breath * 0.035f + amp * 0.09f
        val baseRadius = (this.size.minDimension * 0.30f) * breathScale

        // Radial outer halo
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    haloColor.copy(alpha = 0.42f + amp * 0.25f),
                    haloColor.copy(alpha = 0.14f),
                    Color.Transparent
                ),
                center = center,
                radius = baseRadius * 1.95f
            ),
            radius = baseRadius * 1.95f,
            center = center
        )

        // Two expanding fading rings while LISTENING
        if (state == NovaOrbState.LISTENING) {
            listOf(0f, 0.5f).forEach { offset ->
                val t = (ripple + offset) % 1f
                drawCircle(
                    color = rimColor.copy(alpha = (1f - t) * 0.55f),
                    radius = baseRadius * (1.05f + t * 0.85f),
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
            }
        }

        // Error pulse ring
        if (state == NovaOrbState.ERROR) {
            drawCircle(
                color = colors.error.copy(alpha = 0.4f + 0.3f * ((breath + 1f) * 0.5f)),
                radius = baseRadius * 1.28f,
                center = center,
                style = Stroke(width = 2.5.dp.toPx())
            )
        }

        // ARCHER golden-spiral 3D particle sphere (~400 particles)
        if (style == NovaOrbStyle.ARCHER) {
            val count = 400
            val goldenAngle = PI * (3.0 - sqrt(5.0))
            val yaw = Math.toRadians(rotation.toDouble())
            val cosY = cos(yaw)
            val sinY = sin(yaw)
            val sphereR = baseRadius * 1.2f
            for (i in 0 until count) {
                val y = 1.0 - (i.toDouble() / (count - 1)) * 2.0
                val radiusAtY = sqrt((1.0 - y * y).coerceAtLeast(0.0))
                val theta = goldenAngle * i
                val x0 = cos(theta) * radiusAtY
                val z0 = sin(theta) * radiusAtY
                val x = x0 * cosY - z0 * sinY
                val z = x0 * sinY + z0 * cosY
                val depth = ((z + 1.0) * 0.5).toFloat().coerceIn(0f, 1f)
                val jitter = if (amp > 0.02f) sin((i * 0.4f + rotation * 0.1f).toDouble()).toFloat() * amp * 8f else 0f
                val px = cx + (x * (sphereR + jitter)).toFloat()
                val py = cy + (y * (sphereR + jitter)).toFloat()
                val dotColor = if (i % 3 == 0) rimColor else coreColor
                drawCircle(
                    color = dotColor.copy(alpha = 0.16f + depth * 0.78f),
                    radius = (1.1f + depth * 2.1f).dp.toPx(),
                    center = Offset(px, py)
                )
            }
            return@Canvas
        }

        // Core sphere radial gradient
        val coreBrush = when (style) {
            NovaOrbStyle.AURORA -> Brush.sweepGradient(
                colors = listOf(coreColor, haloColor, rimColor, colors.lagoon, coreColor),
                center = center
            )
            NovaOrbStyle.GLASS -> Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.75f),
                    coreColor.copy(alpha = 0.65f),
                    haloColor.copy(alpha = 0.85f)
                ),
                center = Offset(cx - baseRadius * 0.28f, cy - baseRadius * 0.30f),
                radius = baseRadius * 1.45f
            )
            else -> Brush.radialGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.85f),
                    coreColor,
                    haloColor.copy(alpha = 0.90f)
                ),
                center = Offset(cx - baseRadius * 0.22f, cy - baseRadius * 0.25f),
                radius = baseRadius * 1.35f
            )
        }
        drawCircle(brush = coreBrush, radius = baseRadius, center = center)

        // Subtle rim stroke
        drawCircle(
            color = rimColor.copy(alpha = 0.55f),
            radius = baseRadius,
            center = center,
            style = Stroke(width = 1.5.dp.toPx())
        )

        // Specular white highlight arc for GLASS style
        if (style == NovaOrbStyle.GLASS) {
            drawArc(
                color = Color.White.copy(alpha = 0.78f),
                startAngle = 205f,
                sweepAngle = 72f,
                useCenter = false,
                topLeft = Offset(cx - baseRadius * 0.76f, cy - baseRadius * 0.76f),
                size = Size(baseRadius * 1.52f, baseRadius * 1.52f),
                style = Stroke(width = 3.2.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        // Rotating 100-degree arc while CONNECTING
        if (state == NovaOrbState.CONNECTING) {
            val arcR = baseRadius * 1.32f
            drawArc(
                color = rimColor,
                startAngle = rotation,
                sweepAngle = 100f,
                useCenter = false,
                topLeft = Offset(cx - arcR, cy - arcR),
                size = Size(arcR * 2f, arcR * 2f),
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        // Orbiting particles per style (none for MINIMAL or ERROR)
        val particleCount = when {
            state == NovaOrbState.ERROR -> 0
            style == NovaOrbStyle.MINIMAL -> 0
            style == NovaOrbStyle.ENERGY -> 8
            style == NovaOrbStyle.PLASMA -> 6
            style == NovaOrbStyle.GLASS -> 3
            else -> 5
        }
        repeat(particleCount) { idx ->
            val angleDeg = rotation * (if (idx % 2 == 0) 1f else -1f) + idx * (360f / particleCount)
            val angleRad = Math.toRadians(angleDeg.toDouble())
            val orbitRx = baseRadius * (1.28f + (idx % 3) * 0.14f)
            val orbitRy = baseRadius * (0.58f + (idx % 2) * 0.55f)
            val px = cx + (cos(angleRad) * orbitRx).toFloat()
            val py = cy + (sin(angleRad) * orbitRy).toFloat()
            drawCircle(
                color = (if (idx % 2 == 0) rimColor else coreColor).copy(alpha = 0.85f),
                radius = (2.6f + (idx % 2) * 1.2f).dp.toPx(),
                center = Offset(px, py)
            )
        }
    }
}

@Composable
private fun rememberStaticFloat(value: Float): androidx.compose.runtime.State<Float> =
    androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(value) }
