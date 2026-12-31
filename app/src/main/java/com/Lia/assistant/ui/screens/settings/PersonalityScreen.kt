package com.Lia.assistant.ui.screens.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Mood
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SentimentSatisfied
import androidx.compose.material.icons.filled.TheaterComedy
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.data.Personality
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaTopBar
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.ui.theme.nightSky

private fun iconForPersonality(p: Personality): ImageVector = when (p) {
    Personality.NORMAL -> Icons.Default.AutoAwesome
    Personality.FRIENDLY -> Icons.Default.SentimentSatisfied
    Personality.PROFESSIONAL -> Icons.Default.Work
    Personality.FUNNY -> Icons.Default.Mood
    Personality.COMPANION -> Icons.Default.FavoriteBorder
    Personality.GF_MODE -> Icons.Default.Favorite
    Personality.TEACHER -> Icons.Default.School
    Personality.DEVELOPER -> Icons.Default.Code
    Personality.HUNGRY -> Icons.Default.Restaurant
    Personality.NAUTANKI -> Icons.Default.TheaterComedy
    Personality.SASSY_ZOYA -> Icons.Default.Bolt
}

@Composable
fun PersonalityScreen(
    appState: NovaAppState,
    onBack: () -> Unit
) {
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nightSky(colors.lotus)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        NovaTopBar(
            title = "Personality",
            subtitle = "Changes take effect immediately",
            onBack = onBack
        )

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(NovaSpacing.lg),
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.md),
            verticalArrangement = Arrangement.spacedBy(NovaSpacing.md),
            modifier = Modifier.fillMaxSize()
        ) {
            items(Personality.entries) { p ->
                val selected = p == appState.personality
                val scale by animateFloatAsState(
                    targetValue = if (selected && !reducedMotion) 1.04f else 1f,
                    animationSpec = spring(stiffness = 450f, dampingRatio = 0.72f),
                    label = "personalityScale"
                )
                val alpha = if (selected) 1f else 0.78f

                NovaGlassCard(
                    elevation = if (selected) 12.dp else 4.dp,
                    borderColor = if (selected) colors.accent else colors.surfaceBorder,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(142.dp)
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            this.alpha = alpha
                        },
                    onClick = { appState.applyPersonality(p) }
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background((if (selected) colors.accent else colors.textTertiary).copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = iconForPersonality(p),
                            contentDescription = null,
                            tint = if (selected) colors.accent else colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = p.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (selected) colors.accent else colors.textPrimary
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = p.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        maxLines = 2
                    )
                }
            }
        }
    }
}
