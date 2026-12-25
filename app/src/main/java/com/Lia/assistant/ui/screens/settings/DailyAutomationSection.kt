package com.Lia.assistant.ui.screens.settings

import android.app.TimePickerDialog
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import android.content.Intent
import android.provider.Settings
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.ModeNight
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.Lia.assistant.core.BlockedCaller
import com.Lia.assistant.core.BlockedCallersStore
import com.Lia.assistant.core.FrequentCaller
import com.Lia.assistant.core.FrequentCallersStore
import com.Lia.assistant.core.IstTimeHelper
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaSectionHeader
import com.Lia.assistant.ui.components.NovaSettingsRow
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.voice.AutoReplyGuard
import com.Lia.assistant.voice.VoiceForegroundService

@Composable
fun DailyAutomationSection(appState: NovaAppState) {
    val context = LocalContext.current
    val colors = LocalNovaColors.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var favorites by remember { mutableStateOf<List<FrequentCaller>>(FrequentCallersStore.getFavorites(context)) }
    var blockedList by remember { mutableStateOf<List<BlockedCaller>>(BlockedCallersStore.getBlocked(context)) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                appState.refreshCustomAlarmFromPrefs()
                favorites = FrequentCallersStore.getFavorites(context)
                blockedList = BlockedCallersStore.getBlocked(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    NovaSectionHeader("Alarms & Daily Schedule")
    NovaGlassCard(elevation = 5.dp) {
        NovaSettingsRow(
            icon = Icons.Default.WbSunny,
            title = "Morning Greeting",
            subtitle = "Speaks Good Morning + exact IST time via AlarmManager",
            value = IstTimeHelper.formatShortHourMinute(appState.morningGreetingHour, appState.morningGreetingMinute),
            checked = appState.morningGreetingEnabled,
            onCheckedChange = { enabled -> appState.applyMorningGreeting(enabled) },
            onClick = {
                TimePickerDialog(
                    context,
                    { _, h, m -> appState.applyMorningGreeting(enabled = true, hour = h, minute = m) },
                    appState.morningGreetingHour,
                    appState.morningGreetingMinute,
                    false
                ).show()
            }
        )
        NovaSettingsRow(
            icon = Icons.Default.ModeNight,
            title = "Good Night Greeting",
            subtitle = "Speaks Good Night reminder even when app is closed",
            value = IstTimeHelper.formatShortHourMinute(appState.nightGreetingHour, appState.nightGreetingMinute),
            checked = appState.nightGreetingEnabled,
            onCheckedChange = { enabled -> appState.applyNightGreeting(enabled) },
            onClick = {
                TimePickerDialog(
                    context,
                    { _, h, m -> appState.applyNightGreeting(enabled = true, hour = h, minute = m) },
                    appState.nightGreetingHour,
                    appState.nightGreetingMinute,
                    false
                ).show()
            }
        )

        if (appState.customAlarmEnabled) {
            Spacer(Modifier.height(NovaSpacing.xs))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = NovaSpacing.xs, vertical = NovaSpacing.xs)
            ) {
                Icon(
                    imageVector = Icons.Default.Alarm,
                    contentDescription = "Active voice alarm",
                    tint = colors.accent,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(NovaSpacing.sm))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Voice Alarm: ${appState.customAlarmLabel.ifBlank {
                            IstTimeHelper.formatHindiLabel(appState.customAlarmHour, appState.customAlarmMinute)
                        }}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textPrimary
                    )
                    Text(
                        text = IstTimeHelper.formatShortHourMinute(appState.customAlarmHour, appState.customAlarmMinute),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                IconButton(
                    onClick = { appState.cancelCustomAlarm() },
                    modifier = Modifier.testTag("cancel_voice_alarm_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Cancel voice alarm",
                        tint = colors.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }

    NovaSectionHeader("Away Mode & Auto-Reply")
    NovaGlassCard(elevation = 5.dp) {
        NovaSettingsRow(
            icon = Icons.Default.NotificationsOff,
            title = "Away Mode (मैं पास न हूँ)",
            subtitle = "Enables busy auto-reply when away; cellular call audio still requires default dialer",
            checked = appState.awayModeEnabled,
            onCheckedChange = { appState.applyAwayModeEnabled(it) }
        )
        NovaSettingsRow(
            icon = Icons.AutoMirrored.Filled.Reply,
            title = "WhatsApp Auto-Reply",
            subtitle = "Sends once per message while Away: \"${AutoReplyGuard.DEFAULT_FIXED_REPLY}\"",
            checked = appState.whatsappAutoReplyEnabled,
            onCheckedChange = { appState.applyWhatsAppAutoReplyEnabled(it) }
        )
        Text(
            text = "Instagram mention auto-story is kept confirmation-first to protect your public account from unintended posts.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textTertiary,
            modifier = Modifier.padding(top = NovaSpacing.xs)
        )
    }

    NovaSectionHeader("पसंदीदा (Frequent Callers)")
    NovaGlassCard(elevation = 4.dp) {
        if (favorites.isEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(NovaSpacing.sm),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Default.Favorite,
                    contentDescription = null,
                    tint = colors.textTertiary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Contacts you call 2+ times appear here automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        } else {
            favorites.forEach { fav ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Favorite,
                        contentDescription = null,
                        tint = colors.lotus,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(NovaSpacing.sm))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = fav.name,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "${fav.number} · ${fav.callCount} calls",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    IconButton(
                        onClick = {
                            FrequentCallersStore.removeFavorite(context, fav.number.ifBlank { fav.name })
                            favorites = FrequentCallersStore.getFavorites(context)
                        },
                        modifier = Modifier.testTag("remove_favorite_${fav.name}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Remove ${fav.name} from favorites",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }

    NovaSectionHeader("ब्लॉक किए नंबर (Blocked Callers)")
    NovaGlassCard(elevation = 4.dp) {
        if (blockedList.isEmpty()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(NovaSpacing.sm),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(
                    imageVector = Icons.Default.Block,
                    contentDescription = null,
                    tint = colors.textTertiary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Repeat unknown callers (3+ in 10 min) are blocked automatically. Saved contacts & favorites are never auto-blocked.",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
        } else {
            blockedList.forEach { item ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Block,
                        contentDescription = null,
                        tint = colors.error,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(NovaSpacing.sm))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "${item.number} · ${item.reason}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    IconButton(
                        onClick = {
                            BlockedCallersStore.unblock(context, item.number)
                            blockedList = BlockedCallersStore.getBlocked(context)
                        },
                        modifier = Modifier.testTag("unblock_${item.number}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Unblock ${item.label}",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }

    NovaSectionHeader("Background & Safety Controls")
    NovaGlassCard(elevation = 4.dp) {
        NovaSettingsRow(
            icon = Icons.Default.BatteryChargingFull,
            title = "Battery Optimization",
            subtitle = "Exempt ${appState.assistantName} so alarms and Always-On stay active",
            onClick = {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    )
                }
            }
        )
        NovaSettingsRow(
            icon = Icons.Default.StopCircle,
            title = "Stop Listening Now",
            subtitle = "Immediately turn off Always-On mic & foreground listener",
            iconTint = colors.error,
            onClick = {
                appState.applyAlwaysOnEnabled(false)
                VoiceForegroundService.stop(context)
            }
        )
        Text(
            text = "Call & download safety note: Live 5-min AI voice inside cellular calls needs a full Default Dialer InCallService, and WhatsApp VoIP calls cannot be answered or spoken into by third-party apps. Unknown website APK sideloading is disabled for safety; use Play Store verification.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textTertiary,
            modifier = Modifier.padding(top = NovaSpacing.xs)
        )
    }
}
