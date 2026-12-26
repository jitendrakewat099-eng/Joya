package com.Lia.assistant.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.outlined.Notifications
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
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaSpacing

@Composable
fun SoftCircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color? = null,
    testTag: String? = null
) {
    val colors = LocalNovaColors.current
    val bgBrush = if (colors.isDark) {
        Brush.verticalGradient(listOf(colors.surfaceRaised, colors.surface))
    } else {
        Brush.verticalGradient(listOf(Color.White, Color(0xFFF1F6FD)))
    }
    Box(
        modifier = modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .size(48.dp)
            .shadow(
                elevation = if (colors.isDark) 6.dp else 10.dp,
                shape = CircleShape,
                ambientColor = colors.depthShadow,
                spotColor = colors.depthShadow
            )
            .clip(CircleShape)
            .background(bgBrush)
            .border(
                BorderStroke(
                    width = 1.dp,
                    color = if (colors.isDark) colors.surfaceBorder else Color.White.copy(alpha = 0.92f)
                ),
                CircleShape
            )
            .semantics { this.contentDescription = contentDescription }
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint ?: colors.textPrimary,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
fun SoftScreenHeader(
    title: String,
    onBack: (() -> Unit)? = null,
    onMenu: (() -> Unit)? = null,
    onBell: (() -> Unit)? = null,
    trailing: @Composable (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = LocalNovaColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = NovaSpacing.md, vertical = NovaSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        when {
            onBack != null -> SoftCircleIconButton(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                onClick = onBack,
                testTag = "soft_header_back_button"
            )
            onMenu != null -> SoftCircleIconButton(
                icon = Icons.Default.Menu,
                contentDescription = "Menu",
                onClick = onMenu,
                testTag = "soft_header_menu_button"
            )
        }
        Spacer(Modifier.width(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall.copy(
                fontWeight = FontWeight.ExtraBold,
                fontSize = 24.sp,
                letterSpacing = (-0.4).sp
            ),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (trailing != null) {
            trailing()
        }
        if (onBell != null) {
            Spacer(Modifier.width(8.dp))
            SoftCircleIconButton(
                icon = Icons.Outlined.Notifications,
                contentDescription = "Notifications and alerts",
                onClick = onBell,
                testTag = "soft_header_bell_button"
            )
        }
    }
}

@Composable
fun SoftRaisedCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    elevation: Dp = 10.dp,
    padding: PaddingValues = PaddingValues(18.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalNovaColors.current
    val bgBrush = if (colors.isDark) {
        Brush.verticalGradient(listOf(colors.surfaceRaised, colors.surface))
    } else {
        Brush.verticalGradient(listOf(Color(0xFFFBFCFF), Color(0xFFEFF5FD)))
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (colors.isDark) elevation * 0.6f else elevation,
                shape = shape,
                ambientColor = colors.depthShadow,
                spotColor = colors.depthShadow
            )
            .clip(shape)
            .background(bgBrush)
            .border(
                BorderStroke(
                    1.2.dp,
                    if (colors.isDark) colors.surfaceBorder else Color.White.copy(alpha = 0.92f)
                ),
                shape
            )
            .then(
                if (onClick != null) {
                    Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable(role = Role.Button, onClick = onClick)
                } else Modifier
            )
            .padding(padding),
        content = content
    )
}

@Composable
fun SoftPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    testTag: String? = null
) {
    val colors = LocalNovaColors.current
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .fillMaxWidth()
            .height(50.dp)
            .shadow(
                elevation = if (enabled) 8.dp else 0.dp,
                shape = shape,
                ambientColor = colors.accentGlow,
                spotColor = colors.accentGlow
            )
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    if (enabled) listOf(Color(0xFF83C2FF), Color(0xFF3A94FA))
                    else listOf(colors.textTertiary.copy(alpha = 0.3f), colors.textTertiary.copy(alpha = 0.3f))
                )
            )
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            ),
            color = if (colors.isDark) colors.onAccent else Color(0xFF0E213C),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SoftSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    testTag: String? = null
) {
    val colors = LocalNovaColors.current
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .fillMaxWidth()
            .height(50.dp)
            .shadow(
                elevation = if (colors.isDark) 3.dp else 6.dp,
                shape = shape,
                ambientColor = colors.depthShadow,
                spotColor = colors.depthShadow
            )
            .clip(shape)
            .background(
                if (colors.isDark) colors.surfaceRaised else Color.White
            )
            .border(
                BorderStroke(1.dp, if (colors.isDark) colors.surfaceBorder else Color(0xFFEAF2FC)),
                shape
            )
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmall.copy(
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp
            ),
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun SoftSafetyNoteCard(
    text: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalNovaColors.current
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = if (colors.isDark) 2.dp else 5.dp,
                shape = shape,
                ambientColor = colors.depthShadow,
                spotColor = colors.depthShadow
            )
            .clip(shape)
            .background(if (colors.isDark) colors.surface else Color(0xFFF9FBFF))
            .border(
                BorderStroke(1.dp, if (colors.isDark) colors.surfaceBorder else Color.White),
                shape
            )
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(16.dp)
                .clip(CircleShape)
                .background(colors.success.copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(colors.success)
            )
        }
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(
                fontWeight = FontWeight.SemiBold,
                lineHeight = 18.sp
            ),
            color = colors.textPrimary,
            modifier = Modifier.weight(1f)
        )
    }
}
