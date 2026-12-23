package com.Lia.assistant.ui.fx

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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion

enum class ZoyaAuraState { IDLE, LISTENING, SPEAKING, OFFLINE_QUEUED }

@Composable
fun ZoyaOverlayScaffold(
    auraState: ZoyaAuraState,
    signalBars: Int, // 0..4 (1-2 bars shows weak network)
    isOfflineQueued: Boolean,
    isLocked: Boolean,
    assistantLabel: String = "Zoya",
    trailingActions: @Composable RowScope.() -> Unit = {},
    content: @Composable BoxScope.() -> Unit
) {
    val reducedMotion = LocalNovaReducedMotion.current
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

    val auraColors = when (auraState) {
        ZoyaAuraState.SPEAKING -> listOf(Color(0xFF00E5FF), Color(0xFF7C4DFF), Color(0xFF00E5FF))
        ZoyaAuraState.LISTENING -> listOf(Color(0xFF38BDF8), Color(0xFF22D3EE), Color(0xFF38BDF8))
        ZoyaAuraState.OFFLINE_QUEUED -> listOf(Color(0xFFF59E0B), Color(0xFFFB7185), Color(0xFFF59E0B))
        ZoyaAuraState.IDLE -> listOf(Color(0xFF64748B), Color(0xFF38BDF8), Color(0xFF64748B))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF070B14))
            .drawWithContent {
                drawContent()
                val brush = Brush.sweepGradient(
                    colors = auraColors.map { it.copy(alpha = pulseAlpha) }
                )
                // Soft outer ambient edge bloom
                drawRect(
                    brush = brush,
                    style = Stroke(width = 16.dp.toPx()),
                    alpha = 0.20f
                )
                // Crisp glowing border stroke
                drawRect(
                    brush = brush,
                    style = Stroke(width = 5.5.dp.toPx())
                )
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = assistantLabel,
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val safeBars = signalBars.coerceIn(0, 4)
                    Text(
                        text = if (isOfflineQueued) "Queued" else "$safeBars bars",
                        color = if (safeBars <= 2 || isOfflineQueued) Color(0xFFFBBF24) else Color(0xFF94A3B8),
                        style = MaterialTheme.typography.labelMedium
                    )
                    Icon(
                        imageVector = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = if (isLocked) "Locked" else "Unlocked",
                        tint = if (isLocked) Color(0xFFF87171) else Color(0xFF34D399),
                        modifier = Modifier.size(18.dp)
                    )
                    trailingActions()
                }
            }
            Spacer(Modifier.height(12.dp))
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), content = content)
        }
    }
}
