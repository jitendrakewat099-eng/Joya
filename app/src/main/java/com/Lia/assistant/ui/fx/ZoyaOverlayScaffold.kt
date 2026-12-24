package com.Lia.assistant.ui.fx

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Lia.assistant.data.AssistantBrand
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import com.Lia.assistant.voice.ZoyaGlowController
import com.Lia.assistant.voice.ZoyaGlowPalette

enum class ZoyaAuraState { IDLE, LISTENING, SPEAKING, OFFLINE_QUEUED }

@Composable
fun ZoyaOverlayScaffold(
    auraState: ZoyaAuraState,
    signalBars: Int, // 0..4 (1-2 bars shows weak network)
    isOfflineQueued: Boolean,
    isLocked: Boolean,
    assistantLabel: String = AssistantBrand.NAME,
    transparentCanvas: Boolean = false,
    trailingActions: @Composable RowScope.() -> Unit = {},
    content: @Composable BoxScope.() -> Unit
) {
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current
    val activeGlow by ZoyaGlowController.activeGlow.collectAsStateWithLifecycle()
    val activeGlowLabel by ZoyaGlowController.activeLabel.collectAsStateWithLifecycle()

    val pulseAlpha = if (reducedMotion) {
        when (auraState) {
            ZoyaAuraState.SPEAKING -> 0.9f
            ZoyaAuraState.LISTENING -> 0.8f
            ZoyaAuraState.OFFLINE_QUEUED -> 0.6f
            ZoyaAuraState.IDLE -> 0.4f
        }
    } else {
        val transition = rememberInfiniteTransition(label = "zoya_aura")
        val anim by transition.animateFloat(
            initialValue = when (auraState) {
                ZoyaAuraState.IDLE -> 0.25f
                ZoyaAuraState.OFFLINE_QUEUED -> 0.35f
                ZoyaAuraState.LISTENING -> 0.55f
                ZoyaAuraState.SPEAKING -> 0.65f
            },
            targetValue = when (auraState) {
                ZoyaAuraState.IDLE -> 0.45f
                ZoyaAuraState.OFFLINE_QUEUED -> 0.65f
                ZoyaAuraState.LISTENING -> 0.95f
                ZoyaAuraState.SPEAKING -> 1.0f
            },
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = when (auraState) {
                        ZoyaAuraState.SPEAKING -> 750
                        ZoyaAuraState.LISTENING -> 1100
                        else -> 2200
                    },
                    easing = FastOutSlowInEasing
                ),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse_alpha"
        )
        anim
    }

    val targetPrimary = when {
        activeGlow.id != ZoyaGlowPalette.IDLE.id -> Color(activeGlow.colorArgb)
        auraState == ZoyaAuraState.OFFLINE_QUEUED -> Color(ZoyaGlowPalette.byAlert("general_notification").colorArgb)
        auraState == ZoyaAuraState.SPEAKING -> Color(ZoyaGlowPalette.byAlert("voice_transcription").colorArgb)
        auraState == ZoyaAuraState.LISTENING -> Color(ZoyaGlowPalette.byAlert("touch_start_listening").colorArgb)
        else -> Color(ZoyaGlowPalette.IDLE.colorArgb)
    }
    val targetSecondary = when {
        activeGlow.id != ZoyaGlowPalette.IDLE.id && activeGlow.id in setOf(9, 16, 27) ->
            Color(ZoyaGlowPalette.byAlert("good_morning_mode").colorArgb)
        auraState == ZoyaAuraState.OFFLINE_QUEUED ->
            Color(ZoyaGlowPalette.byAlert("confirmation_pending").colorArgb)
        auraState == ZoyaAuraState.SPEAKING ->
            Color(ZoyaGlowPalette.byAlert("wake_word_zoya").colorArgb)
        else ->
            Color(ZoyaGlowPalette.byAlert("screen_tap").colorArgb)
    }
    val animatedPrimary by animateColorAsState(targetPrimary, tween(380), label = "zoyaPrimaryGlow")
    val animatedSecondary by animateColorAsState(targetSecondary, tween(380), label = "zoyaSecondaryGlow")
    val auraColors = listOf(animatedPrimary, animatedSecondary, animatedPrimary)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(if (transparentCanvas) Modifier else Modifier.background(colors.background))
            .drawWithContent {
                drawContent()
                val brush = Brush.sweepGradient(
                    colors = auraColors.map { it.copy(alpha = pulseAlpha) }
                )
                // Soft outer ambient edge bloom
                drawRect(
                    brush = brush,
                    style = Stroke(width = 14.dp.toPx()),
                    alpha = 0.20f
                )
                // Crisp glowing border stroke
                drawRect(
                    brush = brush,
                    style = Stroke(width = 4.dp.toPx())
                )
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(animatedPrimary)
                    )
                    Text(
                        text = assistantLabel,
                        color = colors.textPrimary,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (activeGlow.id != ZoyaGlowPalette.IDLE.id && activeGlowLabel.isNotBlank()) {
                        Text(
                            text = activeGlowLabel,
                            color = animatedPrimary,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val safeBars = signalBars.coerceIn(0, 4)
                    Text(
                        text = if (isOfflineQueued) "Queued" else "$safeBars bars",
                        color = if (safeBars <= 2 || isOfflineQueued) colors.warning else colors.textSecondary,
                        style = MaterialTheme.typography.labelMedium
                    )
                    Icon(
                        imageVector = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = if (isLocked) "Locked" else "Unlocked",
                        tint = if (isLocked) colors.error else colors.success,
                        modifier = Modifier.size(18.dp)
                    )
                    trailingActions()
                }
            }
            Spacer(Modifier.height(8.dp))
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), content = content)
        }
    }
}
