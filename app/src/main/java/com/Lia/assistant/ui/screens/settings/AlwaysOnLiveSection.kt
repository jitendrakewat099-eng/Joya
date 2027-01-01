package com.Lia.assistant.ui.screens.settings

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Hearing
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaSectionHeader
import com.Lia.assistant.ui.components.NovaSettingsRow
import com.Lia.assistant.ui.components.rememberWakeStandbyToggle
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaRadii
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.voice.StandbyState
import com.Lia.assistant.voice.VoiceForegroundService
import com.Lia.assistant.voice.VoiceServiceMode
import com.Lia.assistant.voice.WakeWordMatcher
import com.Lia.assistant.voice.WakeWordStandbyManager

/**
 * Settings section for 24/7 Call-to-Talk Wake-Word Live Mode.
 * Keeps Joya in low-power on-device standby until called by name, then opens full Gemini Live voice chat.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlwaysOnLiveSection(appState: NovaAppState) {
    val context = LocalContext.current
    val colors = LocalNovaColors.current
    val onToggleStandby = rememberWakeStandbyToggle(appState)

    val serviceMode by VoiceForegroundService.mode.collectAsStateWithLifecycle()
    val standbyState by WakeWordStandbyManager.state.collectAsStateWithLifecycle()
    val wakeCount by WakeWordStandbyManager.wakeCount.collectAsStateWithLifecycle()
    val lastHeard by WakeWordStandbyManager.lastHeard.collectAsStateWithLifecycle()
    val usingOnDevice by WakeWordStandbyManager.usingOnDevice.collectAsStateWithLifecycle()

    var customPhrase by remember(appState.wakePhrase) { mutableStateOf(appState.wakePhrase) }

    val statusLabel = when {
        serviceMode == VoiceServiceMode.LIVE -> "लाइव बातचीत चालू है"
        standbyState == StandbyState.LISTENING_FOR_WAKE -> "24/7 स्टैंडबाय — \"${appState.wakePhrase}\" बोलिए"
        standbyState == StandbyState.PAUSED_NO_MIC -> "माइक अनुमति चाहिए"
        standbyState == StandbyState.UNAVAILABLE -> "डिवाइस पर Speech Recognizer उपलब्ध नहीं"
        appState.wakeWordEnabled -> "तैयार — सेवा शुरू करने के लिए टॉगल दबाएँ"
        else -> "बंद"
    }
    val statusColor = when {
        serviceMode == VoiceServiceMode.LIVE -> colors.accent
        standbyState == StandbyState.LISTENING_FOR_WAKE -> colors.lagoon
        standbyState == StandbyState.PAUSED_NO_MIC || standbyState == StandbyState.UNAVAILABLE -> colors.warning
        else -> colors.textTertiary
    }

    NovaSectionHeader("24/7 लाइव बुलाने पर सुनो")
    NovaGlassCard(elevation = 6.dp) {
        NovaSettingsRow(
            icon = Icons.Default.Hearing,
            title = "वेक वर्ड (\"${appState.wakePhrase}\")",
            subtitle = "बैकग्राउंड में हल्के, बैटरी बचाने वाले मोड में सुनती है",
            checked = appState.wakeWordEnabled,
            onCheckedChange = onToggleStandby,
            modifier = Modifier.testTag("wake_word_toggle_switch")
        )

        Spacer(Modifier.height(NovaSpacing.sm))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(NovaRadii.md))
                .background(statusColor.copy(alpha = 0.14f))
                .padding(horizontal = NovaSpacing.md, vertical = NovaSpacing.sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(statusColor)
            )
            Spacer(Modifier.width(NovaSpacing.sm))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textPrimary
                )
                if (standbyState == StandbyState.LISTENING_FOR_WAKE || wakeCount > 0) {
                    val engineText = if (usingOnDevice) "ऑन-डिवाइस" else "डिफ़ॉल्ट"
                    Text(
                        text = "इंजन: $engineText • जागी: $wakeCount बार" +
                            if (lastHeard.isNotBlank()) " • आख़िरी: \"${lastHeard.take(28)}\"" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
        }

        Spacer(Modifier.height(NovaSpacing.md))

        Text(
            text = "बुलाने का शब्द (Wake Phrase)",
            style = MaterialTheme.typography.labelLarge,
            color = colors.textSecondary
        )
        Spacer(Modifier.height(NovaSpacing.xs))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(NovaSpacing.xs)
        ) {
            WakeWordMatcher.PRESET_PHRASES.forEach { preset ->
                FilterChip(
                    selected = appState.wakePhrase.equals(preset, ignoreCase = true),
                    onClick = {
                        customPhrase = preset
                        appState.applyWakePhrase(preset)
                    },
                    label = { Text(preset) },
                    modifier = Modifier.testTag("wake_preset_${preset.replace(" ", "_")}")
                )
            }
        }

        Spacer(Modifier.height(NovaSpacing.xs))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = customPhrase,
                onValueChange = { customPhrase = it.take(36) },
                label = { Text("अपना शब्द लिखें") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("wake_phrase_input")
            )
            IconButton(
                onClick = { appState.applyWakePhrase(customPhrase) },
                modifier = Modifier.testTag("wake_phrase_save_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Save,
                    contentDescription = "Save wake phrase",
                    tint = colors.accent
                )
            }
        }

        Spacer(Modifier.height(NovaSpacing.md))

        Text(
            text = "चुप रहने पर वापस स्टैंडबाय (API बचत)",
            style = MaterialTheme.typography.labelLarge,
            color = colors.textSecondary
        )
        Spacer(Modifier.height(NovaSpacing.xs))
        val sleepOptions = listOf(1 to "1 मिनट", 2 to "2 मिनट", 5 to "5 मिनट", 0 to "हमेशा लाइव")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(NovaSpacing.xs)
        ) {
            sleepOptions.forEach { (mins, label) ->
                FilterChip(
                    selected = appState.standbyIdleSleepMinutes == mins,
                    onClick = { appState.applyStandbyIdleSleepMinutes(mins) },
                    label = { Text(label) },
                    modifier = Modifier.testTag("wake_idle_${mins}m")
                )
            }
        }

        Spacer(Modifier.height(NovaSpacing.md))

        Text(
            text = "धीमा नेट मोड (1–2 टावर पर आवाज़ न टूटे)",
            style = MaterialTheme.typography.labelLarge,
            color = colors.textSecondary
        )
        Spacer(Modifier.height(NovaSpacing.xs))
        val bwOptions = listOf("AUTO" to "ऑटो (1–2 टावर)", "ON" to "हमेशा चालू", "OFF" to "बंद")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs),
            verticalArrangement = Arrangement.spacedBy(NovaSpacing.xs)
        ) {
            bwOptions.forEach { (key, label) ->
                FilterChip(
                    selected = appState.lowBandwidthMode == key,
                    onClick = { appState.applyLowBandwidthMode(key) },
                    label = { Text(label) },
                    modifier = Modifier.testTag("low_bw_${key.lowercase()}")
                )
            }
        }

        Spacer(Modifier.height(NovaSpacing.md))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.sm)
        ) {
            OutlinedButton(
                onClick = {
                    val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                    runCatching { context.startActivity(intent) }
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("wake_battery_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Default.BatteryChargingFull,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(NovaSpacing.xs))
                Text("बैटरी छूट")
            }
            OutlinedButton(
                onClick = {
                    val hasKey = com.Lia.assistant.data.ApiKeyStore.hasKey(context)
                    val hasMic = androidx.core.content.ContextCompat.checkSelfPermission(
                        context,
                        android.Manifest.permission.RECORD_AUDIO
                    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                    if (!hasKey) {
                        android.widget.Toast.makeText(
                            context,
                            "पहले Settings में Gemini API key डालें",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    } else if (!hasMic) {
                        onToggleStandby(true)
                    } else {
                        VoiceForegroundService.start(context, fromWakeWord = true)
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("wake_test_live_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Mic,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(NovaSpacing.xs))
                Text("अभी बोलें")
            }
        }

        Spacer(Modifier.height(NovaSpacing.sm))
        Text(
            text = "नोट: Android 14+ पर फ़ोन रीस्टार्ट होने के बाद माइक दोबारा चालू करने के लिए नोटिफ़िकेशन पर 1 बार टैप करना ज़रूरी होता है। फ़ोन कॉल के दौरान सिस्टम माइक को प्राथमिकता देता है।",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textTertiary
        )
    }
}
