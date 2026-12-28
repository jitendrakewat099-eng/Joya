package com.Lia.assistant.ui.navigation

import android.Manifest
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.MarkChatRead
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.Lia.assistant.action.IncomingCallAnnouncer
import com.Lia.assistant.action.NovaAccessibilityService
import com.Lia.assistant.agent.whatsapp.LiaNotificationListenerService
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
    val notifEnabled = LiaNotificationListenerService.isEnabled(context)
    var callPermsGranted by remember { mutableStateOf(IncomingCallAnnouncer.hasPermissions(context)) }
    val callPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        callPermsGranted = IncomingCallAnnouncer.hasPermissions(context)
    }

    NovaSettingsRow(
        icon = Icons.Default.AccessibilityNew,
        title = "Screen Control (Direct)",
        subtitle = "Optional Accessibility assistant for taps, Story stickers & reading",
        value = if (enabled) "On" else "Off",
        onClick = onOpenDisclosure
    )
    NovaSettingsRow(
        icon = Icons.Default.MarkChatRead,
        title = "Message Reader (Notifications)",
        subtitle = "WhatsApp, Instagram DM, Telegram, SMS & Call alerts sunane ke liye",
        value = if (notifEnabled) "On" else "Off",
        onClick = {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
    )
    NovaSettingsRow(
        icon = Icons.Default.Call,
        title = "Call Reader & Answer",
        subtitle = "Call aane par naam batane aur bolne par uthane/katne ke liye",
        value = if (callPermsGranted) "On" else "Allow",
        onClick = {
            val perms = buildList {
                add(Manifest.permission.READ_PHONE_STATE)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    add(Manifest.permission.ANSWER_PHONE_CALLS)
                }
            }.toTypedArray()
            callPermLauncher.launch(perms)
        },
        modifier = Modifier.testTag("call_permissions_row")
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
