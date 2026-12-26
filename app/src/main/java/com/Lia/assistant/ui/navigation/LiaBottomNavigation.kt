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
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CenterFocusStrong
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.data.NovaOrbStyle
import com.Lia.assistant.ui.theme.LocalNovaColors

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
    val pillShape = RoundedCornerShape(34.dp)
    val barBg = if (colors.isDark) {
        Brush.verticalGradient(listOf(colors.surfaceRaised, colors.surface))
    } else {
        Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFEEF5FD)))
    }
    val micOuterGradient = Brush.radialGradient(
        colors = when (orbState) {
            NovaOrbState.LISTENING, NovaOrbState.SPEAKING -> listOf(
                Color(0xFF9AD4FF),
                colors.accent,
                colors.accent.copy(alpha = 0.85f)
            )
            NovaOrbState.ERROR -> listOf(colors.error.copy(alpha = 0.8f), colors.error)
            else -> listOf(Color(0xFFA7D4FF), Color(0xFF5FA8FF), Color(0xFF3E8FF8))
        }
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(68.dp)
                .shadow(
                    elevation = if (colors.isDark) 12.dp else 16.dp,
                    shape = pillShape,
                    ambientColor = colors.depthShadow,
                    spotColor = colors.depthShadow
                )
                .clip(pillShape)
                .background(barBg)
                .border(
                    BorderStroke(
                        1.2.dp,
                        if (colors.isDark) colors.surfaceBorder else Color.White.copy(alpha = 0.95f)
                    ),
                    pillShape
                )
                .padding(horizontal = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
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
                label = "Scan",
                selected = currentRoute == LiaRoutes.SKETCH,
                selectedIcon = Icons.Filled.CenterFocusStrong,
                unselectedIcon = Icons.Outlined.CenterFocusStrong,
                testTag = "nav_scan",
                onClick = { onNavigate(LiaRoutes.SKETCH) }
            )
            Spacer(Modifier.size(64.dp))
            NavTabItem(
                label = "Yaadein",
                selected = currentRoute == LiaRoutes.YAADEIN,
                selectedIcon = Icons.Filled.Psychology,
                unselectedIcon = Icons.Outlined.Psychology,
                testTag = "nav_yaadein",
                onClick = { onNavigate(LiaRoutes.YAADEIN) }
            )
            NavTabItem(
                label = "Chat",
                selected = currentRoute == LiaRoutes.CHAT,
                selectedIcon = Icons.Filled.ChatBubble,
                unselectedIcon = Icons.Outlined.ChatBubbleOutline,
                testTag = "nav_chat",
                onClick = { onNavigate(LiaRoutes.CHAT) }
            )
        }

        // Raised center glowing blue Mic button
        Box(
            modifier = Modifier
                .offset(y = (-12).dp)
                .size(66.dp)
                .shadow(
                    elevation = 16.dp,
                    shape = CircleShape,
                    ambientColor = colors.accent.copy(alpha = 0.55f),
                    spotColor = colors.accent.copy(alpha = 0.55f)
                )
                .clip(CircleShape)
                .background(micOuterGradient)
                .border(BorderStroke(2.dp, Color.White.copy(alpha = 0.72f)), CircleShape)
                .semantics { contentDescription = "Talk live with $assistantName" }
                .clickable(role = Role.Button, onClick = onOpenVoice)
                .testTag("nav_talk_orb"),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.92f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Mic,
                    contentDescription = null,
                    tint = colors.accent,
                    modifier = Modifier.size(24.dp)
                )
            }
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
    val pillShape = RoundedCornerShape(18.dp)
    val bgModifier = if (selected) {
        Modifier
            .background(
                Brush.verticalGradient(
                    if (colors.isDark) listOf(colors.accent.copy(alpha = 0.35f), colors.accent.copy(alpha = 0.2f))
                    else listOf(Color(0xFF91CAFF), Color(0xFF4CA0FF))
                ),
                pillShape
            )
    } else {
        Modifier
    }
    val tint = when {
        selected && colors.isDark -> colors.accent
        selected -> Color(0xFF0E2547)
        else -> colors.textPrimary.copy(alpha = 0.76f)
    }
    Column(
        modifier = Modifier
            .defaultMinSize(minWidth = 58.dp, minHeight = 50.dp)
            .clip(pillShape)
            .then(bgModifier)
            .clickable(role = Role.Tab, onClick = onClick)
            .testTag(testTag)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = if (selected) selectedIcon else unselectedIcon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(21.dp)
        )
        Spacer(Modifier.height(1.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
            ),
            color = tint,
            maxLines = 1
        )
    }
}
