package com.Lia.assistant.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Web
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.Lia.assistant.data.ChatMessage
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import com.Lia.assistant.ui.theme.NovaRadii
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.ui.theme.depthSurface

@Composable
fun NovaMessageBubble(
    message: ChatMessage,
    modifier: Modifier = Modifier,
    onCopy: (() -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
    onSpeak: (() -> Unit)? = null,
    onOpenForge: (() -> Unit)? = null
) {
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current
    val enterProgress = remember(message.id) { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(message.id, reducedMotion) {
        if (reducedMotion) {
            enterProgress.snapTo(1f)
        } else if (enterProgress.value < 1f) {
            enterProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
            )
        }
    }
    val shape = RoundedCornerShape(
        topStart = NovaRadii.md,
        topEnd = NovaRadii.md,
        bottomStart = if (message.isUser) NovaRadii.md else 6.dp,
        bottomEnd = if (message.isUser) 6.dp else NovaRadii.md
    )
    val bg = when {
        message.isError -> colors.error.copy(alpha = 0.16f)
        message.isUser -> colors.userBubble
        else -> colors.assistantBubble
    }
    val border = when {
        message.isError -> colors.error.copy(alpha = 0.55f)
        message.isUser -> colors.accent.copy(alpha = 0.32f)
        else -> colors.surfaceBorder
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer {
                alpha = enterProgress.value
                if (!reducedMotion) {
                    translationY = (1f - enterProgress.value) * 12.dp.toPx()
                }
            },
        horizontalAlignment = if (message.isUser) Alignment.End else Alignment.Start
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 312.dp)
                .depthSurface(shape = shape, elevation = 4.dp)
                .clip(shape)
                .background(bg)
                .border(BorderStroke(1.dp, border), shape)
                .padding(horizontal = NovaSpacing.lg, vertical = NovaSpacing.md)
        ) {
            Column {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (message.isError) colors.error else colors.textPrimary
                )
                if (message.isForgeLaunch && onOpenForge != null) {
                    Spacer(Modifier.height(NovaSpacing.sm))
                    NovaButton(
                        text = "Open Website Forge",
                        onClick = onOpenForge,
                        style = NovaButtonStyle.PRIMARY,
                        icon = Icons.Default.Web
                    )
                }
            }
        }
        if (!message.isUser && !message.isStreaming) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(0.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onCopy != null) {
                    IconButton(onClick = onCopy) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Copy reply",
                            tint = colors.textTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (onSpeak != null && !message.isError) {
                    IconButton(onClick = onSpeak) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                            contentDescription = "Read reply aloud",
                            tint = colors.textTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (onRetry != null) {
                    IconButton(onClick = onRetry) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Retry reply",
                            tint = colors.textTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
