package com.Lia.assistant.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShortText
import androidx.compose.material.icons.automirrored.filled.Shortcut
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Emergency
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.ModeNight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.Lia.assistant.core.CustomCommand
import com.Lia.assistant.core.CustomCommandStore
import com.Lia.assistant.core.JoyaHealthCheck
import com.Lia.assistant.core.ResponseFeedbackStore
import com.Lia.assistant.core.ResponseLengthPref
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.ui.components.NovaButton
import com.Lia.assistant.ui.components.NovaButtonStyle
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaPickerDialog
import com.Lia.assistant.ui.components.NovaSectionHeader
import com.Lia.assistant.ui.components.NovaSettingsRow
import com.Lia.assistant.ui.components.NovaTextField
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaSpacing

@Composable
fun ReliabilityAndCustomSection(appState: NovaAppState) {
    val context = LocalContext.current
    val colors = LocalNovaColors.current

    var health by remember { mutableStateOf(JoyaHealthCheck.runAndRecord(context)) }
    var historyCount by remember { mutableStateOf(JoyaHealthCheck.loadHistory(context).size) }
    var shortcuts by remember { mutableStateOf(CustomCommandStore.load(context)) }
    val feedbackCounts = remember { ResponseFeedbackStore.counts(context) }

    var showEmergencyDialog by remember { mutableStateOf(false) }
    var showAddShortcutDialog by remember { mutableStateOf(false) }
    var showLengthPicker by remember { mutableStateOf(false) }

    var kwDraft by remember { mutableStateOf(appState.emergencyKeyword) }
    var emNameDraft by remember { mutableStateOf(appState.emergencyContactName) }
    var emNumDraft by remember { mutableStateOf(appState.emergencyContactNumber) }

    var phraseDraft by remember { mutableStateOf("") }
    var actionTypeDraft by remember { mutableStateOf("app") }
    var targetDraft by remember { mutableStateOf("") }

    NovaSectionHeader("System Health & Always-On")
    NovaGlassCard(elevation = 5.dp) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Default.HealthAndSafety,
                contentDescription = "Health status",
                tint = if (health.isHealthy) colors.success else colors.warning,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(NovaSpacing.sm))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = health.summaryHindi(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary
                )
                Text(
                    text = "Mic: ${if (health.micGranted) "OK" else "Off"} · Net: ${health.networkQuality.label} · Key: ${if (health.apiKeyPresent) "OK" else "Missing"} · Checks: $historyCount",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary
                )
            }
            IconButton(
                onClick = {
                    health = JoyaHealthCheck.runAndRecord(context)
                    historyCount = JoyaHealthCheck.loadHistory(context).size
                },
                modifier = Modifier.testTag("health_check_refresh_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "Refresh health check",
                    tint = colors.accent
                )
            }
        }
        Spacer(Modifier.height(NovaSpacing.xs))
        NovaSettingsRow(
            icon = Icons.AutoMirrored.Filled.ShortText,
            title = "Reply Length",
            subtitle = "Helpful 👍 ${feedbackCounts.first} · 👎 ${feedbackCounts.second} (stored locally)",
            value = appState.responseLengthPref.displayName,
            onClick = { showLengthPicker = true }
        )
        NovaSettingsRow(
            icon = Icons.Default.ModeNight,
            title = "Night Quiet Volume",
            subtitle = "Caps voice volume gently between 10 PM – 6 AM IST",
            checked = appState.nightQuietModeEnabled,
            onCheckedChange = { appState.applyNightQuietModeEnabled(it) }
        )
        Text(
            text = "Honest limits: Mobile cloud AI cannot guarantee <0.1s latency (offline clock/alarm/battery/storage/torch respond instantly). Speaker-only voiceprint isolation & whisper separation are not built in. After reboot on Android 14+, tap the Joya notification once to resume the mic.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textTertiary,
            modifier = Modifier.padding(top = NovaSpacing.xs)
        )
    }

    NovaSectionHeader("Emergency Keyword & Contact")
    NovaGlassCard(elevation = 4.dp) {
        NovaSettingsRow(
            icon = Icons.Default.Emergency,
            title = "Keyword: \"${appState.emergencyKeyword}\"",
            subtitle = if (appState.emergencyContactNumber.isNotBlank()) {
                "${appState.emergencyContactName.ifBlank { "Emergency Contact" }} · ${appState.emergencyContactNumber}"
            } else {
                "Tap to set a trusted number to dial immediately"
            },
            value = if (appState.emergencyContactNumber.isNotBlank()) "Ready" else "Set",
            iconTint = colors.error,
            onClick = {
                kwDraft = appState.emergencyKeyword
                emNameDraft = appState.emergencyContactName
                emNumDraft = appState.emergencyContactNumber
                showEmergencyDialog = true
            }
        )
    }

    NovaSectionHeader("Custom Voice Shortcuts")
    NovaGlassCard(elevation = 4.dp) {
        if (shortcuts.isEmpty()) {
            Text(
                text = "Create phrases like \"घर चलो\" -> Maps destination, or open any app/website instantly.",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        } else {
            shortcuts.forEach { cmd ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Shortcut,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(NovaSpacing.sm))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "\"${cmd.phrase}\"",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "${cmd.actionType.uppercase()} · ${cmd.target}",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                    }
                    IconButton(
                        onClick = {
                            shortcuts = CustomCommandStore.remove(context, cmd.phrase)
                        },
                        modifier = Modifier.testTag("remove_shortcut_${cmd.phrase}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete shortcut ${cmd.phrase}",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(NovaSpacing.sm))
        NovaButton(
            text = "Add Shortcut",
            icon = Icons.Default.Add,
            style = NovaButtonStyle.SECONDARY,
            onClick = {
                phraseDraft = ""
                actionTypeDraft = "app"
                targetDraft = ""
                showAddShortcutDialog = true
            },
            testTag = "add_custom_shortcut_button"
        )
    }

    if (showEmergencyDialog) {
        AlertDialog(
            onDismissRequest = { showEmergencyDialog = false },
            containerColor = colors.surfaceRaised,
            title = { Text("Emergency Trigger", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(NovaSpacing.sm)) {
                    NovaTextField(
                        value = kwDraft,
                        onValueChange = { kwDraft = it },
                        placeholder = "Keyword (e.g. आपातकालीन)"
                    )
                    NovaTextField(
                        value = emNameDraft,
                        onValueChange = { emNameDraft = it },
                        placeholder = "Contact Name (e.g. Papa)"
                    )
                    NovaTextField(
                        value = emNumDraft,
                        onValueChange = { emNumDraft = it },
                        placeholder = "Phone Number (+91...)"
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        appState.applyEmergencySettings(kwDraft, emNameDraft, emNumDraft)
                        showEmergencyDialog = false
                    }
                ) { Text("Save", color = colors.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showEmergencyDialog = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    if (showAddShortcutDialog) {
        AlertDialog(
            onDismissRequest = { showAddShortcutDialog = false },
            containerColor = colors.surfaceRaised,
            title = { Text("Add Voice Shortcut", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(NovaSpacing.sm)) {
                    NovaTextField(
                        value = phraseDraft,
                        onValueChange = { phraseDraft = it },
                        placeholder = "Phrase (e.g. घर चलो)"
                    )
                    NovaTextField(
                        value = actionTypeDraft,
                        onValueChange = { actionTypeDraft = it },
                        placeholder = "Type: app, maps, url, or call"
                    )
                    NovaTextField(
                        value = targetDraft,
                        onValueChange = { targetDraft = it },
                        placeholder = "Target (e.g. YouTube / Home / +91...)"
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (phraseDraft.isNotBlank() && targetDraft.isNotBlank()) {
                            shortcuts = CustomCommandStore.upsert(
                                context,
                                CustomCommand(phraseDraft, actionTypeDraft, targetDraft)
                            )
                        }
                        showAddShortcutDialog = false
                    }
                ) { Text("Save", color = colors.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showAddShortcutDialog = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    if (showLengthPicker) {
        NovaPickerDialog(
            title = "Reply Length",
            options = ResponseLengthPref.entries,
            selected = appState.responseLengthPref,
            labelOf = { it.displayName },
            descriptionOf = { it.promptHint },
            onSelect = { appState.applyResponseLengthPref(it) },
            onDismiss = { showLengthPicker = false }
        )
    }
}
