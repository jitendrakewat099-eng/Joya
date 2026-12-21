package com.Lia.assistant.ui.screens.splash

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import com.Lia.assistant.data.AssistantBrand
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.ui.fx.LiaOrb3D
import com.Lia.assistant.ui.theme.InstrumentSerifFamily
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import com.Lia.assistant.ui.theme.NovaSpacing
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

object SplashSession {
    @Volatile
    var played: Boolean = false
}

@Composable
fun LiaSplash3D(
    assistantName: String,
    onFinished: () -> Unit
) {
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current
    val progress = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val fadeOut = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        if (reducedMotion) {
            delay(500)
        } else {
            progress.animateTo(1f, tween(1350, easing = FastOutSlowInEasing))
            delay(450)
            fadeOut.animateTo(0f, tween(380))
        }
        SplashSession.played = true
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = fadeOut.value }
            .background(
                Brush.verticalGradient(
                    listOf(colors.backgroundGradientTop, colors.background)
                )
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                SplashSession.played = true
                onFinished()
            },
        contentAlignment = Alignment.Center
    ) {
        // Streaking particle starfield condensing toward the center
        if (!reducedMotion) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val maxR = size.maxDimension * 0.65f
                val p = progress.value
                repeat(48) { i ->
                    val angle = (i / 48f) * (Math.PI * 2.0)
                    val radius = maxR * (1f - p * 0.88f) * (0.45f + (i % 5) * 0.14f)
                    val tail = radius + 24.dp.toPx() * (1f - p)
                    val x1 = cx + (cos(angle) * radius).toFloat()
                    val y1 = cy + (sin(angle) * radius).toFloat()
                    val x2 = cx + (cos(angle) * tail).toFloat()
                    val y2 = cy + (sin(angle) * tail).toFloat()
                    drawLine(
                        color = (if (i % 2 == 0) colors.accent else colors.lagoon)
                            .copy(alpha = (1f - p * 0.45f) * 0.55f),
                        start = Offset(x1, y1),
                        end = Offset(x2, y2),
                        strokeWidth = 2.dp.toPx()
                    )
                }
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(NovaSpacing.xl)
        ) {
            Box(
                modifier = Modifier.graphicsLayer {
                    val s = 0.62f + progress.value * 0.38f
                    scaleX = s
                    scaleY = s
                    alpha = progress.value.coerceIn(0.15f, 1f)
                }
            ) {
                LiaOrb3D(
                    state = NovaOrbState.IDLE,
                    size = 188.dp,
                    amplitude = (1f - progress.value) * 0.35f,
                    assistantName = assistantName
                )
            }
            Spacer(Modifier.height(NovaSpacing.xl))
            Text(
                text = assistantName.ifBlank { AssistantBrand.NAME },
                fontFamily = InstrumentSerifFamily,
                fontStyle = FontStyle.Normal,
                style = MaterialTheme.typography.displayLarge,
                color = colors.textPrimary,
                modifier = Modifier.graphicsLayer {
                    alpha = ((progress.value - 0.35f) / 0.65f).coerceIn(0f, 1f)
                    translationY = (1f - progress.value) * 20f
                }
            )
            Spacer(Modifier.height(NovaSpacing.xs))
            Text(
                text = AssistantBrand.TAGLINE,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                modifier = Modifier.graphicsLayer {
                    alpha = ((progress.value - 0.55f) / 0.45f).coerceIn(0f, 1f)
                }
            )
        }
    }
}
