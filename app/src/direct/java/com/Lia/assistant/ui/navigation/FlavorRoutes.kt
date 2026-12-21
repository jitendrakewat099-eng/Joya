package com.Lia.assistant.ui.navigation

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.Lia.assistant.action.NovaAccessibilityService
import com.Lia.assistant.ui.components.NovaButton
import com.Lia.assistant.ui.components.NovaButtonStyle
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaSettingsRow
import com.Lia.assistant.ui.components.NovaTopBar
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.ui.theme.nightSky

object FlavorRoutes {
    const val ACCESSIBILITY_DISCLOSURE = "accessibility_disclosure"
    const val HAS_ACCESSIBILITY_FEATURES = true
}

fun NavGraphBuilder.registerAccessibilityDisclosureRoute(onBack: () -> Unit) {
    composable(FlavorRoutes.ACCESSIBILITY_DISCLOSURE) {
        AccessibilityDisclosureScreen(onBack = onBack)
    }
}

@Composable
fun FlavorAccessibilitySettingsRows(onOpenDisclosure: () -> Unit) {
    val context = LocalContext.current
    val enabled = NovaAccessibilityService.isEnabled(context)
    NovaSettingsRow(
        icon = Icons.Default.AccessibilityNew,
        title = "Screen Control (Direct)",
        subtitle = "Optional Accessibility assistant for taps & reading",
        value = if (enabled) "On" else "Off",
        onClick = onOpenDisclosure
    )
}

@Composable
private fun AccessibilityDisclosureScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val colors = LocalNovaColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .nightSky(colors.accent)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = NovaSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(NovaSpacing.md)
    ) {
        NovaTopBar(title = "Accessibility Disclosure", onBack = onBack)
        NovaGlassCard {
            Text(
                text = "How Joya (Direct) uses Accessibility",
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary
            )
            Spacer(Modifier.height(NovaSpacing.sm))
            Text(
                text = "• Reads visible screen elements ONLY when you ask.\n" +
                    "• Taps, types, and scrolls only for commands you initiate.\n" +
                    "• Always asks for explicit confirmation before publishing any social media post or irreversible action.\n" +
                    "• Immediately stops on login, CAPTCHA, or two-factor authentication screens.\n" +
                    "• Never logs or stores screen text.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
            Spacer(Modifier.height(NovaSpacing.lg))
            NovaButton(
                text = "Open Accessibility Settings",
                onClick = {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                },
                style = NovaButtonStyle.PRIMARY,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
