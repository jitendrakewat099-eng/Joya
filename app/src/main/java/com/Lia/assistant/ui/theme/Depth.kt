package com.Lia.assistant.ui.theme

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.sin

data class DeviceTilt(val x: Float = 0f, val y: Float = 0f)

@Composable
fun rememberDeviceTilt(enabled: Boolean = true): State<DeviceTilt> {
    val reducedMotion = LocalNovaReducedMotion.current
    val context = LocalContext.current
    val state = remember { mutableStateOf(DeviceTilt()) }

    DisposableEffect(context, enabled && !reducedMotion) {
        if (!enabled || reducedMotion) {
            state.value = DeviceTilt()
            return@DisposableEffect onDispose {}
        }
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accel = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (sensorManager == null || accel == null) {
            return@DisposableEffect onDispose {}
        }
        var filteredX = 0f
        var filteredY = 0f
        val alpha = 0.12f
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val nx = (event.values[0] / 9.81f).coerceIn(-1f, 1f)
                val ny = (event.values[1] / 9.81f).coerceIn(-1f, 1f)
                filteredX += alpha * (nx - filteredX)
                filteredY += alpha * (ny - filteredY)
                state.value = DeviceTilt(x = -filteredX, y = filteredY)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sensorManager.registerListener(listener, accel, SensorManager.SENSOR_DELAY_GAME)
        onDispose {
            sensorManager.unregisterListener(listener)
        }
    }
    return state
}

private data class StarPoint(val xFrac: Float, val yFrac: Float, val radius: Float, val alpha: Float)

private val NightStars: List<StarPoint> = List(54) { idx ->
    val f = idx.toFloat()
    val x = ((sin(f * 12.9898f) * 43758.5453f) % 1f + 1f) % 1f
    val y = ((sin(f * 78.233f) * 24634.6345f) % 1f + 1f) % 1f
    val r = 0.8f + (idx % 3) * 0.55f
    val a = 0.12f + (idx % 5) * 0.08f
    StarPoint(x, y, r, a)
}

fun Modifier.nightSky(
    ambientTint: Color? = null,
    tiltX: Float = 0f,
    tiltY: Float = 0f
): Modifier = composed {
    val colors = LocalNovaColors.current
    val effectiveTint = ambientTint ?: colors.accent
    drawBehind {
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(colors.backgroundGradientTop, colors.background)
            )
        )
        // Soft ambient purple-pink light field
        val glowCenter = Offset(
            x = size.width * 0.5f + tiltX * 18.dp.toPx(),
            y = size.height * 0.34f + tiltY * 14.dp.toPx()
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    effectiveTint.copy(alpha = if (colors.isDark) 0.24f else 0.10f),
                    Color.Transparent
                ),
                center = glowCenter,
                radius = size.width * 0.88f
            ),
            radius = size.width * 0.88f,
            center = glowCenter
        )
        if (colors.isDark) {
            val pinkCenter = Offset(
                x = size.width * 0.18f + tiltX * 10.dp.toPx(),
                y = size.height * 0.52f + tiltY * 8.dp.toPx()
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        colors.accentSecondary.copy(alpha = 0.12f),
                        Color.Transparent
                    ),
                    center = pinkCenter,
                    radius = size.width * 0.72f
                ),
                radius = size.width * 0.72f,
                center = pinkCenter
            )
            // Sparse star field with subtle tilt parallax (dark mode only)
            NightStars.forEachIndexed { idx, star ->
                val depth = 0.35f + (idx % 3) * 0.3f
                val sx = ((star.xFrac * size.width) + tiltX * 10.dp.toPx() * depth)
                    .mod(size.width)
                val sy = ((star.yFrac * size.height) + tiltY * 8.dp.toPx() * depth)
                    .mod(size.height)
                drawCircle(
                    color = colors.textPrimary.copy(alpha = star.alpha),
                    radius = star.radius.dp.toPx(),
                    center = Offset(sx, sy)
                )
            }
        } else {
            // Subtle crisp light-blue atmospheric highlight for soft neumorphic mode
            val topHighlight = Offset(
                x = size.width * 0.85f + tiltX * 8.dp.toPx(),
                y = size.height * 0.14f + tiltY * 6.dp.toPx()
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.52f),
                        Color.Transparent
                    ),
                    center = topHighlight,
                    radius = size.width * 0.72f
                ),
                radius = size.width * 0.72f,
                center = topHighlight
            )
            val bottomGlow = Offset(
                x = size.width * 0.16f,
                y = size.height * 0.84f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        colors.accentSecondary.copy(alpha = 0.11f),
                        Color.Transparent
                    ),
                    center = bottomGlow,
                    radius = size.width * 0.75f
                ),
                radius = size.width * 0.75f,
                center = bottomGlow
            )
        }
    }
}

fun Modifier.depthSurface(
    shape: Shape,
    elevation: Dp = 6.dp
): Modifier = composed {
    val colors = LocalNovaColors.current
    shadow(
        elevation = if (colors.isDark) elevation else elevation * 0.9f,
        shape = shape,
        ambientColor = colors.depthShadow,
        spotColor = colors.depthShadow
    ).drawWithContent {
        drawContent()
        // Subtle top rim highlight line for raised neumorphic feel
        drawRoundRect(
            brush = Brush.verticalGradient(
                colors = listOf(colors.rimLight, Color.Transparent),
                startY = 0f,
                endY = 20.dp.toPx()
            ),
            cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx()),
            alpha = if (colors.isDark) 0.45f else 0.72f
        )
    }
}
