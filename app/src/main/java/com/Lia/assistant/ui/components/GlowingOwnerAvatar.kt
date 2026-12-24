package com.Lia.assistant.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Lia.assistant.R
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import com.Lia.assistant.voice.ZoyaGlowController
import com.Lia.assistant.voice.ZoyaGlowPalette

/**
 * Circular owner portrait surrounded by a live animated aura ring synced with
 * [ZoyaGlowController.activeGlow] (falling back to theme accent/lotus when idle).
 */
@Composable
fun GlowingOwnerAvatar(
    size: Dp,
    ownerName: String,
    modifier: Modifier = Modifier,
    ringWidth: Dp = 3.dp
) {
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current
    val activeGlow by ZoyaGlowController.activeGlow.collectAsStateWithLifecycle()

    val targetPrimary = if (activeGlow.id != ZoyaGlowPalette.IDLE.id) {
        Color(activeGlow.colorArgb)
    } else {
        colors.accent
    }
    val targetSecondary = if (activeGlow.id != ZoyaGlowPalette.IDLE.id && activeGlow.id in setOf(9, 16, 27)) {
        colors.warning
    } else {
        colors.lotus
    }

    val primaryGlow by animateColorAsState(
        targetValue = targetPrimary,
        animationSpec = tween(durationMillis = 480),
        label = "ownerAvatarGlowPrimary"
    )
    val secondaryGlow by animateColorAsState(
        targetValue = targetSecondary,
        animationSpec = tween(durationMillis = 480),
        label = "ownerAvatarGlowSecondary"
    )

    val transition = rememberInfiniteTransition(label = "ownerAvatarAura")
    val spinAngle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 5200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "ownerAvatarSpin"
    )
    val pulseAlpha by transition.animateFloat(
        initialValue = 0.34f,
        targetValue = 0.66f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ownerAvatarPulse"
    )

    val haloPadding = (size * 0.16f).coerceIn(6.dp, 20.dp)
    val outerSize = size + haloPadding * 2
    val effectiveAngle = if (reducedMotion) 25f else spinAngle
    val effectivePulse = if (reducedMotion) 0.46f else pulseAlpha

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(outerSize)
            .drawBehind {
                val radius = this.size.minDimension / 2f
                // Soft ambient radial halo behind portrait
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primaryGlow.copy(alpha = effectivePulse),
                            secondaryGlow.copy(alpha = effectivePulse * 0.4f),
                            Color.Transparent
                        ),
                        center = center,
                        radius = radius
                    ),
                    radius = radius
                )
                // Rotating luminous rim ring
                val strokePx = ringWidth.toPx()
                val ringRadius = (size.toPx() / 2f) + strokePx * 1.15f
                rotate(degrees = effectiveAngle) {
                    drawCircle(
                        brush = Brush.sweepGradient(
                            colors = listOf(
                                primaryGlow,
                                secondaryGlow,
                                colors.lagoon,
                                primaryGlow
                            )
                        ),
                        radius = ringRadius,
                        style = Stroke(width = strokePx)
                    )
                }
            }
    ) {
        Image(
            painter = painterResource(id = R.drawable.owner_jitendra),
            contentDescription = if (ownerName.isNotBlank()) "$ownerName portrait" else "Owner portrait",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(colors.surfaceRaised)
                .border(1.5.dp, colors.surfaceBorder, CircleShape)
                .padding(0.dp)
        )
    }
}
