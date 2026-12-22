package com.Lia.assistant.ui.navigation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.data.NovaOrbStyle
import com.Lia.assistant.ui.fx.LiaOrb3D
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaRadii
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.ui.theme.depthSurface

@Composable
fun LiaBottomNavigation(
    currentRoute: String?,
    orbState: NovaOrbState,
    orbStyle: NovaOrbStyle,
    amplitude: Float,
    assistantName: String,
    onNavigate: (String) -> Unit,
    onOpenVoice: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalNovaColors.current
    val pillShape = RoundedCornerShape(NovaRadii.pill)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = NovaSpacing.lg, vertical = NovaSpacing.sm),
        contentAlignment = Alignment.BottomCenter
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .depthSurface(pillShape, elevation = 14.dp)
                .clip(pillShape)
                .background(colors.surface.copy(alpha = 0.94f))
                .border(
                    BorderStroke(
                        1.dp,
                        androidx.compose.ui.graphics.Brush.horizontalGradient(
                            listOf(
                                colors.accent.copy(alpha = 0.45f),
                                colors.surfaceBorder,
                                colors.accentSecondary.copy(alpha = 0.40f)
                            )
                        )
                    ),
                    pillShape
                )
                .padding(horizontal = NovaSpacing.sm),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically
        ) {
            NavTabItem(
                label = "Home",
                selected = currentRoute == LiaRoutes.HOME,
                selectedIcon = Icons.Filled.Home,
                unselectedIcon = Icons.Outlined.Home,
                testTag = "nav_home",
                onClick = { onNavigate(LiaRoutes.HOME) }
            )
            NavTabItem(
                label = "Chat",
                selected = currentRoute == LiaRoutes.CHAT,
                selectedIcon = Icons.Filled.ChatBubble,
                unselectedIcon = Icons.Outlined.ChatBubbleOutline,
                testTag = "nav_chat",
                onClick = { onNavigate(LiaRoutes.CHAT) }
            )
            Spacer(Modifier.size(64.dp))
            NavTabItem(
                label = "History",
                selected = currentRoute == LiaRoutes.HISTORY,
                selectedIcon = Icons.Filled.History,
                unselectedIcon = Icons.Outlined.History,
                testTag = "nav_history",
                onClick = { onNavigate(LiaRoutes.HISTORY) }
            )
            NavTabItem(
                label = "Settings",
                selected = currentRoute == LiaRoutes.SETTINGS,
                selectedIcon = Icons.Filled.Settings,
                unselectedIcon = Icons.Outlined.Settings,
                testTag = "nav_settings",
                onClick = { onNavigate(LiaRoutes.SETTINGS) }
            )
        }

        // Raised center glowing orb docked into the floating bar
        Box(
            modifier = Modifier
                .offset(y = (-14).dp)
                .size(68.dp)
                .depthSurface(CircleShape, elevation = 16.dp)
                .clip(CircleShape)
                .background(colors.background)
                .border(
                    BorderStroke(
                        2.dp,
                        androidx.compose.ui.graphics.Brush.linearGradient(
                            listOf(colors.accentSecondary, colors.accent)
                        )
                    ),
                    CircleShape
                )
                .clickable(role = Role.Button, onClick = onOpenVoice)
                .testTag("nav_talk_orb"),
            contentAlignment = Alignment.Center
        ) {
            LiaOrb3D(
                state = orbState,
                size = 62.dp,
                amplitude = amplitude,
                style = orbStyle,
                assistantName = assistantName
            )
        }
    }
}

@Composable
private fun NavTabItem(
    label: String,
    selected: Boolean,
    selectedIcon: ImageVector,
    unselectedIcon: ImageVector,
    testTag: String,
    onClick: () -> Unit
) {
    val colors = LocalNovaColors.current
    val tint = if (selected) colors.accentSecondary else colors.textTertiary
    Column(
        modifier = Modifier
            .defaultMinSize(minWidth = 52.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(NovaRadii.md))
            .clickable(role = Role.Tab, onClick = onClick)
            .testTag(testTag)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (selected) selectedIcon else unselectedIcon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = tint
        )
        Spacer(Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .size(width = 16.dp, height = 2.5.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(
                    if (selected) colors.accentSecondary else androidx.compose.ui.graphics.Color.Transparent
                )
        )
    }
}
