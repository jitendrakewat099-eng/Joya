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
        topStart = 20.dp,
        topEnd = 20.dp,
        bottomStart = if (message.isUser) 20.dp else 6.dp,
        bottomEnd = if (message.isUser) 6.dp else 20.dp
    )
    val bg = when {
        message.isError -> colors.error.copy(alpha = 0.14f)
        message.isUser -> colors.userBubble
        else -> colors.assistantBubble
    }
    val border = when {
        message.isError -> colors.error.copy(alpha = 0.48f)
        message.isUser -> androidx.compose.ui.graphics.Color.White.copy(alpha = if (colors.isDark) 0.25f else 0.7f)
        else -> if (colors.isDark) colors.surfaceBorder else androidx.compose.ui.graphics.Color.White
    }
    val textColor = when {
        message.isError -> colors.error
        message.isUser && !colors.isDark -> androidx.compose.ui.graphics.Color(0xFF0E2547)
        else -> colors.textPrimary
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
                .depthSurface(shape = shape, elevation = if (colors.isDark) 4.dp else 8.dp)
                .clip(shape)
                .background(bg)
                .border(BorderStroke(1.dp, border), shape)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Column {
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = textColor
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
                if (!message.isUser && !message.isStreaming && onCopy != null) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onCopy,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy reply",
                                tint = colors.textTertiary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Text(
                            text = "Copy",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textTertiary
                        )
                        if (onSpeak != null && !message.isError) {
                            IconButton(onClick = onSpeak) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                    contentDescription = "Read reply aloud",
                                    tint = colors.textTertiary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        if (onRetry != null) {
                            IconButton(onClick = onRetry) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Retry reply",
                                    tint = colors.textTertiary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
