package com.Lia.assistant.ui.screens.actions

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
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Web
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaTopBar
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.ui.theme.nightSky

private data class QuickActionTile(
    val title: String,
    val phrase: String,
    val icon: ImageVector,
    val target: String
)

@Composable
fun QuickActionsScreen(
    onBack: () -> Unit,
    onOpenVoice: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenForge: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenCommandCenter: () -> Unit
) {
    val colors = LocalNovaColors.current
    val tiles = listOf(
        QuickActionTile("Command Center", "HUD, Research & Memory", Icons.Default.Dashboard, "CMD"),
        QuickActionTile("Build a Website", "Ek cafe ki website banao", Icons.Default.Web, "FORGE"),
        QuickActionTile("Live Voice Mode", "Real-time Hindi / English", Icons.Default.Mic, "VOICE"),
        QuickActionTile("Open Apps", "YouTube kholo", Icons.AutoMirrored.Filled.OpenInNew, "VOICE"),
        QuickActionTile("Call a Contact", "Mummy ko call karo", Icons.Default.Call, "VOICE"),
        QuickActionTile("Draft Message", "Rahul ko WhatsApp karo", Icons.AutoMirrored.Filled.Message, "VOICE"),
        QuickActionTile("Typed Chat", "Ask anything quickly", Icons.Default.ChatBubbleOutline, "CHAT")
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nightSky(colors.accent)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        NovaTopBar(
            title = "Quick Actions",
            subtitle = "Real tools connected to this device",
            onBack = onBack
        )

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(NovaSpacing.lg),
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.md),
            verticalArrangement = Arrangement.spacedBy(NovaSpacing.md),
            modifier = Modifier.fillMaxSize()
        ) {
            items(tiles) { tile ->
                val tint = when (tile.target) {
                    "FORGE" -> colors.lotus
                    "CHAT" -> colors.lagoon
                    else -> colors.accent
                }
                NovaGlassCard(
                    modifier = Modifier.fillMaxWidth().height(152.dp),
                    onClick = {
                        when (tile.target) {
                            "CMD" -> onOpenCommandCenter()
                            "FORGE" -> onOpenForge()
                            "CHAT" -> onOpenChat()
                            "PERMS" -> onOpenPermissions()
                            else -> onOpenVoice()
                        }
                    }
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(tint.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(tile.icon, null, tint = tint, modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = tile.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "\"${tile.phrase}\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
        }
    }
}
