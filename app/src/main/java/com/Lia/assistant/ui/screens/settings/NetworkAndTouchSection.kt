package com.Lia.assistant.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DataSaverOn
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoNotDisturbOn
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SimCard
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.Lia.assistant.core.NetworkControlConfig
import com.Lia.assistant.core.NetworkLevel
import com.Lia.assistant.core.NetworkMonitorStore
import com.Lia.assistant.core.NetworkSnapshot
import com.Lia.assistant.ui.components.NovaButton
import com.Lia.assistant.ui.components.NovaButtonStyle
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaSectionHeader
import com.Lia.assistant.ui.components.NovaSettingsRow
import com.Lia.assistant.ui.components.NovaTextField
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun NetworkAndTouchSection() {
    val context = LocalContext.current
    val colors = LocalNovaColors.current

    var config by remember { mutableStateOf(NetworkMonitorStore.loadConfig(context)) }
    var snapshot by remember { mutableStateOf<NetworkSnapshot?>(null) }
    var spots by remember { mutableStateOf(NetworkMonitorStore.loadSignalSpots(context)) }
    var offlineQueue by remember { mutableStateOf(NetworkMonitorStore.loadOfflineQueue(context)) }
    var shortcuts by remember { mutableStateOf(NetworkMonitorStore.loadFastShortcuts(context)) }
    var placeDraft by remember { mutableStateOf("") }
    var spotIsWeak by remember { mutableStateOf(true) }
    var shortcutNameDraft by remember { mutableStateOf("") }
    var shortcutStepsDraft by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf<String?>(null) }
    var refreshTick by remember { mutableStateOf(0) }

    fun updateConfig(next: NetworkControlConfig) {
        config = next
        NetworkMonitorStore.saveConfig(context, next)
    }

    // Live 5-second network sampling while this section is visible
    LaunchedEffect(Unit) {
        while (true) {
            snapshot = withContext(Dispatchers.IO) {
                NetworkMonitorStore.sampleNow(context, measureLatency = false)
            }
            delay(NetworkMonitorStore.SAMPLE_INTERVAL_MS)
        }
    }

    NovaSectionHeader("नेटवर्क निगरानी और टच नियंत्रण")
    NovaGlassCard(elevation = 6.dp) {
        // Live Network Telemetry Banner
        val snap = snapshot
        val levelColor = when (snap?.level) {
            NetworkLevel.GOOD -> colors.success
            NetworkLevel.OK -> colors.warning
            NetworkLevel.WEAK, NetworkLevel.OFFLINE -> colors.error
            null -> colors.textSecondary
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceRaised)
                .border(1.dp, levelColor.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                .padding(NovaSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs)
        ) {
            Icon(
                imageVector = Icons.Default.NetworkCheck,
                contentDescription = "नेटवर्क स्थिति",
                tint = levelColor,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = snap?.let { "${it.typeHindi} • ${it.level.labelHindi}" } ?: "नेटवर्क जाँच हो रही है...",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textPrimary
                )
                val details = snap?.let {
                    buildString {
                        append("आज डेटा: ${it.todayDataMb} MB")
                        if (it.latencyMs > 0) append(" • देरी ${it.latencyMs}ms")
                        if (it.packetLossPercent > 0) append(" • खोए पैकेट ${it.packetLossPercent}%")
                    }
                } ?: "हर 5 सेकंड में ताज़ा जांच"
                Text(
                    text = details,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
                snap?.warningsHindi?.firstOrNull()?.let { warn ->
                    Text(
                        text = warn,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.warning
                    )
                }
            }
            IconButton(
                onClick = {
                    statusText = "ताज़ा जाँच शुरू है..."
                    refreshTick++
                },
                modifier = Modifier.testTag("net_refresh_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Refresh,
                    contentDescription = "अभी जाँचें",
                    tint = colors.accent,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        LaunchedEffect(refreshTick) {
            if (refreshTick > 0) {
                val measured = withContext(Dispatchers.IO) {
                    NetworkMonitorStore.sampleNow(context, measureLatency = true)
                }
                snapshot = measured
                statusText = measured.oneLineSummaryHindi
            }
        }

        // Smart switching & data-saving toggles
        Spacer(Modifier.height(NovaSpacing.xs))
        Box(modifier = Modifier.testTag("net_wifi_only_heavy")) {
            NovaSettingsRow(
                icon = Icons.Default.Wifi,
                title = "भारी काम सिर्फ़ वाई-फ़ाई पर",
                subtitle = "मोबाइल डेटा महँगा हो तो बड़े काम वाई-फ़ाई आने पर ही चलें",
                checked = config.wifiOnlyForHeavyTasks,
                onCheckedChange = { updateConfig(config.copy(wifiOnlyForHeavyTasks = it)) }
            )
        }
        Box(modifier = Modifier.testTag("net_light_voice_saver")) {
            NovaSettingsRow(
                icon = Icons.Default.DataSaverOn,
                title = "डेटा बचत में हल्की आवाज़",
                subtitle = "Data Saver चालू हो तो आवाज़ को कम डेटा में भेजें",
                checked = config.lightVoiceOnDataSaver,
                onCheckedChange = { updateConfig(config.copy(lightVoiceOnDataSaver = it)) }
            )
        }
        Box(modifier = Modifier.testTag("net_ask_roaming")) {
            NovaSettingsRow(
                icon = Icons.Default.Public,
                title = "रोमिंग में डेटा से पहले पूछें",
                subtitle = "रोमिंग नेटवर्क पर बड़ा खर्च करने से पहले चेतावनी देगी",
                checked = config.askBeforeRoamingData,
                onCheckedChange = { updateConfig(config.copy(askBeforeRoamingData = it)) }
            )
        }
        Box(modifier = Modifier.testTag("net_failover_3s")) {
            NovaSettingsRow(
                icon = Icons.AutoMirrored.Filled.AltRoute,
                title = "3 सेकंड में दूसरा रास्ता आज़माएँ",
                subtitle = "सर्वर जवाब न दे तो धीमी इंतज़ार के बजाय बैकअप रास्ता लेगी",
                checked = config.failoverAfter3sEnabled,
                onCheckedChange = { updateConfig(config.copy(failoverAfter3sEnabled = it)) }
            )
        }
        Box(modifier = Modifier.testTag("net_voice_only_mode")) {
            NovaSettingsRow(
                icon = Icons.Default.RecordVoiceOver,
                title = "सिर्फ़ आवाज़ से फ़ोन नियंत्रण",
                subtitle = "हाथ से न छू पाएं तो हर काम आवाज़ और एक-एक क़दम बोलकर",
                checked = config.voiceOnlyMode,
                onCheckedChange = { updateConfig(config.copy(voiceOnlyMode = it)) }
            )
        }

        // Daily signal spots memory
        Spacer(Modifier.height(NovaSpacing.sm))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs)
        ) {
            Icon(Icons.Default.LocationOn, contentDescription = "सिग्नल कोने", tint = colors.accent, modifier = Modifier.size(18.dp))
            Text("रोज़ की जगहों के सिग्नल कोने", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
        }
        Spacer(Modifier.height(4.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs),
            modifier = Modifier.fillMaxWidth()
        ) {
            FilterChip(
                selected = spotIsWeak,
                onClick = { spotIsWeak = true },
                label = { Text("कमज़ोर कोना") },
                modifier = Modifier.testTag("net_spot_weak_chip")
            )
            FilterChip(
                selected = !spotIsWeak,
                onClick = { spotIsWeak = false },
                label = { Text("अच्छा कोना") },
                modifier = Modifier.testTag("net_spot_good_chip")
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs)
        ) {
            NovaTextField(
                value = placeDraft,
                onValueChange = { placeDraft = it },
                placeholder = "जगह (जैसे घर का कोना, छत, दफ़्तर)",
                modifier = Modifier
                    .weight(1f)
                    .testTag("net_spot_input")
            )
            IconButton(
                onClick = {
                    val clean = placeDraft.trim()
                    if (clean.isNotEmpty()) {
                        spots = NetworkMonitorStore.saveSignalSpot(context, clean, spotIsWeak)
                        placeDraft = ""
                        statusText = "'$clean' सिग्नल सूची में जुड़ गया।"
                    }
                },
                modifier = Modifier.testTag("net_add_spot_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = "सिग्नल कोना जोड़ें", tint = colors.accent, modifier = Modifier.size(22.dp))
            }
        }
        if (spots.isNotEmpty()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                spots.forEach { spot ->
                    FilterChip(
                        selected = true,
                        onClick = {
                            spots = NetworkMonitorStore.removeSignalSpot(context, spot.id)
                            statusText = "'${spot.placeName}' हटा दिया।"
                        },
                        label = { Text("${if (spot.isWeakSpot) "कमज़ोर" else "अच्छा"}: ${spot.placeName}") },
                        trailingIcon = {
                            Icon(Icons.Default.Close, contentDescription = "हटाएँ", modifier = Modifier.size(16.dp))
                        },
                        modifier = Modifier.testTag("net_spot_chip_${spot.id}")
                    )
                }
            }
        }

        // Offline Queue note
        if (offlineQueue.isNotEmpty()) {
            Spacer(Modifier.height(NovaSpacing.xs))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceRaised)
                    .padding(horizontal = NovaSpacing.sm, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "ऑफ़लाइन कतार: ${offlineQueue.size} काम नेट आने का इंतज़ार कर रहे हैं।",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        NetworkMonitorStore.clearOfflineQueue(context)
                        offlineQueue = emptyList()
                        statusText = "ऑफ़लाइन कतार साफ़ हो गई।"
                    },
                    modifier = Modifier.testTag("net_clear_offline_queue")
                ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "कतार साफ़ करें", tint = colors.textTertiary, modifier = Modifier.size(18.dp))
                }
            }
        }

        // Fast multi-step shortcuts ("तेज़ रास्ते")
        Spacer(Modifier.height(NovaSpacing.sm))
        Text(
            text = "तेज़ रास्ते (${shortcuts.size}) — पैसे/भेजने पर हमेशा रुकेगी",
            style = MaterialTheme.typography.labelLarge,
            color = colors.textPrimary
        )
        Spacer(Modifier.height(4.dp))
        Column(verticalArrangement = Arrangement.spacedBy(NovaSpacing.xs)) {
            shortcuts.forEach { entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceRaised)
                        .border(1.dp, colors.surfaceBorder, RoundedCornerShape(10.dp))
                        .padding(horizontal = NovaSpacing.sm, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(entry.nameHindi, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                        Text(entry.steps.joinToString(" → "), style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                    }
                    IconButton(
                        onClick = {
                            shortcuts = NetworkMonitorStore.removeFastShortcut(context, entry.id)
                            statusText = "'${entry.nameHindi}' रास्ता हटा दिया।"
                        },
                        modifier = Modifier.testTag("net_remove_shortcut_${entry.id}")
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "रास्ता हटाएँ", tint = colors.textTertiary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs)
        ) {
            NovaTextField(
                value = shortcutNameDraft,
                onValueChange = { shortcutNameDraft = it },
                placeholder = "नाम (जैसे शाम)",
                modifier = Modifier
                    .weight(0.6f)
                    .testTag("net_shortcut_name_input")
            )
            NovaTextField(
                value = shortcutStepsDraft,
                onValueChange = { shortcutStepsDraft = it },
                placeholder = "क़दम (कॉमा से अलग)",
                modifier = Modifier
                    .weight(1f)
                    .testTag("net_shortcut_steps_input")
            )
            IconButton(
                onClick = {
                    val name = shortcutNameDraft.trim()
                    if (name.isNotEmpty()) {
                        val steps = shortcutStepsDraft.split(",", "।").map { it.trim() }.filter { it.isNotEmpty() }
                        shortcuts = NetworkMonitorStore.saveFastShortcut(context, name, steps)
                        shortcutNameDraft = ""
                        shortcutStepsDraft = ""
                        statusText = "'$name' तेज़ रास्ता सेव हो गया।"
                    }
                },
                modifier = Modifier.testTag("net_add_shortcut_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = "रास्ता जोड़ें", tint = colors.accent, modifier = Modifier.size(22.dp))
            }
        }

        // Quick Phone & Accessibility Settings Buttons
        Spacer(Modifier.height(NovaSpacing.sm))
        Row(
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            NovaButton(
                text = "बड़े बटन / ज़ूम",
                icon = Icons.Default.ZoomIn,
                style = NovaButtonStyle.SECONDARY,
                onClick = { NetworkMonitorStore.openPhoneSettingsScreen(context, "accessibility") },
                testTag = "net_open_accessibility"
            )
            NovaButton(
                text = "SIM / डेटा",
                icon = Icons.Default.SimCard,
                style = NovaButtonStyle.SECONDARY,
                onClick = { NetworkMonitorStore.openPhoneSettingsScreen(context, "sim") },
                testTag = "net_open_sim"
            )
            NovaButton(
                text = "DND बदलें",
                icon = Icons.Default.DoNotDisturbOn,
                style = NovaButtonStyle.SECONDARY,
                onClick = {
                    val (_, msg) = NetworkMonitorStore.openPhoneSettingsScreen(context, "dnd")
                    statusText = msg
                },
                testTag = "net_toggle_dnd"
            )
            NovaButton(
                text = "बैटरी",
                icon = Icons.Default.BatteryChargingFull,
                style = NovaButtonStyle.SECONDARY,
                onClick = { NetworkMonitorStore.openPhoneSettingsScreen(context, "battery") },
                testTag = "net_open_battery"
            )
            NovaButton(
                text = "स्टोरेज",
                icon = Icons.Default.Storage,
                style = NovaButtonStyle.SECONDARY,
                onClick = { NetworkMonitorStore.openPhoneSettingsScreen(context, "storage") },
                testTag = "net_open_storage"
            )
            NovaButton(
                text = "सेटिंग्स",
                icon = Icons.Default.Settings,
                style = NovaButtonStyle.SECONDARY,
                onClick = { NetworkMonitorStore.openPhoneSettingsScreen(context, "wifi") },
                testTag = "net_open_wifi"
            )
        }

        statusText?.let {
            Spacer(Modifier.height(NovaSpacing.xs))
            Text(text = it, style = MaterialTheme.typography.bodySmall, color = colors.accent)
        }

        // Honest Android & Play boundaries
        Spacer(Modifier.height(NovaSpacing.sm))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(colors.surfaceRaised)
                .border(1.dp, colors.surfaceBorder, RoundedCornerShape(10.dp))
                .padding(NovaSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.Default.Security,
                contentDescription = "सीमा सूचना",
                tint = colors.warning,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(18.dp)
            )
            Text(
                text = "ईमानदार सीमा: Android सामान्य ऐप को दो SIM के बीच अपने आप डेटा बदलने, Wi-Fi का नाम बिना Location अनुमति पढ़ने, या फ़ोन को अपने आप रीस्टार्ट करने की अनुमति नहीं देता। पासवर्ड/OTP/बैंक जैसी सुरक्षित स्क्रीन पर ज़ोया न तो कुछ पढ़ेगी न लिखेगी। स्क्रीन छूना, दो उँगलियों से ज़ूम और नंबर लगाकर चुनना केवल Direct संस्करण में Accessibility चालू होने पर काम करता है।",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary
            )
        }
    }
}
