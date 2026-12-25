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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.Lia.assistant.core.UniversalAppControlConfig
import com.Lia.assistant.core.UniversalAppControlStore
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaSectionHeader
import com.Lia.assistant.ui.components.NovaSettingsRow
import com.Lia.assistant.ui.components.NovaTextField
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaSpacing

@Composable
fun UniversalAppControlSection() {
    val context = LocalContext.current
    val colors = LocalNovaColors.current

    var config by remember { mutableStateOf(UniversalAppControlStore.loadConfig(context)) }
    var routines by remember { mutableStateOf(UniversalAppControlStore.loadRoutines(context)) }
    var mutedAppDraft by remember { mutableStateOf("") }
    var routineNameDraft by remember { mutableStateOf("") }
    var routineAppDraft by remember { mutableStateOf("") }
    var routineStepsDraft by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf<String?>(null) }

    fun updateConfig(next: UniversalAppControlConfig) {
        config = next
        UniversalAppControlStore.saveConfig(context, next)
    }

    NovaSectionHeader("सारे ऐप चलाने के नियम और सुरक्षा")
    NovaGlassCard(elevation = 6.dp) {
        Box(modifier = Modifier.testTag("uac_silent_read")) {
            NovaSettingsRow(
                icon = Icons.Default.VisibilityOff,
                title = "चुपचाप पढ़ो (सिर्फ़ स्क्रीन पर दिखाएँ)",
                subtitle = "निजी संदेश बोलने के बजाय स्क्रीन पर पढ़कर दिखाएगी",
                checked = config.silentReadOnly,
                onCheckedChange = { updateConfig(config.copy(silentReadOnly = it)) }
            )
        }
        Box(modifier = Modifier.testTag("uac_require_read_cmd")) {
            NovaSettingsRow(
                icon = Icons.Default.Lock,
                title = "निजी संदेश \"पढ़ो\" कहने पर ही बोलें",
                subtitle = "जब तक आप \"पढ़ो\" न कहें, संदेश ज़ोर से नहीं पढ़े जाएँगे",
                checked = config.requireReadCommand,
                onCheckedChange = { updateConfig(config.copy(requireReadCommand = it)) }
            )
        }
        Box(modifier = Modifier.testTag("uac_stay_on_app")) {
            NovaSettingsRow(
                icon = Icons.Default.Apps,
                title = "उसी ऐप पर रहें (बदलने से पहले पूछें)",
                subtitle = "दूसरे ऐप पर जाने से पहले आपसे पूछेगी",
                checked = config.stayOnCurrentApp,
                onCheckedChange = { updateConfig(config.copy(stayOnCurrentApp = it)) }
            )
        }

        // Muted notification apps
        Spacer(Modifier.height(NovaSpacing.sm))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs)
        ) {
            Icon(
                imageVector = Icons.Default.NotificationsOff,
                contentDescription = "म्यूट ऐप",
                tint = colors.accent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "नोटिफ़िकेशन म्यूट करने वाले ऐप",
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary
            )
        }
        Spacer(Modifier.height(NovaSpacing.xs))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs)
        ) {
            NovaTextField(
                value = mutedAppDraft,
                onValueChange = { mutedAppDraft = it },
                placeholder = "ऐप का नाम (जैसे Instagram, Telegram)",
                modifier = Modifier
                    .weight(1f)
                    .testTag("uac_muted_app_input")
            )
            IconButton(
                onClick = {
                    val clean = mutedAppDraft.trim()
                    if (clean.isNotEmpty()) {
                        updateConfig(config.copy(mutedNotificationApps = config.mutedNotificationApps + clean))
                        mutedAppDraft = ""
                        statusText = "$clean की सूचनाएँ म्यूट कर दी गई हैं।"
                    }
                },
                modifier = Modifier.testTag("uac_add_muted_app")
            ) {
                Icon(
                    imageVector = Icons.Default.NotificationsOff,
                    contentDescription = "म्यूट ऐप जोड़ें",
                    tint = colors.accent,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        if (config.mutedNotificationApps.isNotEmpty()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                config.mutedNotificationApps.sorted().forEach { appName ->
                    FilterChip(
                        selected = true,
                        onClick = {
                            updateConfig(
                                config.copy(
                                    mutedNotificationApps = config.mutedNotificationApps - appName
                                )
                            )
                            statusText = "$appName की सूचनाएँ फिर चालू हैं।"
                        },
                        label = { Text(appName) },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "$appName हटाएँ",
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.testTag("uac_muted_chip_$appName")
                    )
                }
            }
        }

        // Saved multi-step routines
        Spacer(Modifier.height(NovaSpacing.sm))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs)
        ) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = "सेव किए रूटीन",
                tint = colors.accent,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "सेव किए रूटीन (${routines.size})",
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary
            )
        }
        Spacer(Modifier.height(NovaSpacing.xs))
        Column(verticalArrangement = Arrangement.spacedBy(NovaSpacing.xs)) {
            routines.forEach { entry ->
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
                        Text(
                            text = entry.nameHindi,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        val detail = buildString {
                            if (entry.targetApp.isNotBlank()) append(entry.targetApp)
                            if (entry.stepsSummary.isNotBlank()) {
                                if (isNotEmpty()) append(" • ")
                                append(entry.stepsSummary)
                            }
                        }
                        if (detail.isNotBlank()) {
                            Text(
                                text = detail,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            routines = UniversalAppControlStore.removeRoutine(context, entry.id)
                            statusText = "\"${entry.nameHindi}\" रूटीन हटा दिया गया।"
                        },
                        modifier = Modifier.testTag("uac_remove_routine_${entry.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "रूटीन हटाएँ",
                            tint = colors.textTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Add new routine form
        Spacer(Modifier.height(NovaSpacing.xs))
        Text(
            text = "नया रूटीन जोड़ें (भेजने/पोस्ट/भुगतान से पहले हमेशा रुकेगी)",
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary
        )
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs)
        ) {
            NovaTextField(
                value = routineNameDraft,
                onValueChange = { routineNameDraft = it },
                placeholder = "रूटीन का नाम",
                modifier = Modifier
                    .weight(1f)
                    .testTag("uac_routine_name_input")
            )
            NovaTextField(
                value = routineAppDraft,
                onValueChange = { routineAppDraft = it },
                placeholder = "ऐप",
                modifier = Modifier
                    .weight(0.7f)
                    .testTag("uac_routine_app_input")
            )
        }
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs)
        ) {
            NovaTextField(
                value = routineStepsDraft,
                onValueChange = { routineStepsDraft = it },
                placeholder = "कदम (जैसे: स्टोरी खोलकर एक-एक आगे बढ़ाओ)",
                modifier = Modifier
                    .weight(1f)
                    .testTag("uac_routine_steps_input")
            )
            IconButton(
                onClick = {
                    val name = routineNameDraft.trim()
                    if (name.isNotEmpty()) {
                        routines = UniversalAppControlStore.saveRoutine(
                            context = context,
                            nameHindi = name,
                            targetApp = routineAppDraft.trim().ifBlank { "Instagram" },
                            stepsSummary = routineStepsDraft.trim()
                        )
                        routineNameDraft = ""
                        routineAppDraft = ""
                        routineStepsDraft = ""
                        statusText = "\"$name\" रूटीन सेव हो गया।"
                    }
                },
                modifier = Modifier.testTag("uac_add_routine")
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = "रूटीन जोड़ें",
                    tint = colors.accent,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        statusText?.let {
            Spacer(Modifier.height(NovaSpacing.xs))
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = colors.accent
            )
        }

        // Safety limits & honest Direct vs Play note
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
                contentDescription = "सुरक्षा सीमाएँ",
                tint = colors.warning,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .size(18.dp)
            )
            Text(
                text = "सुरक्षा सीमाएँ: एक साथ ज़्यादा लाइक (${UniversalAppControlStore.MAX_LIKES_PER_HOUR}/घंटा), फ़ॉलो (${UniversalAppControlStore.MAX_FOLLOWS_PER_HOUR}/घंटा) और संदेश (${UniversalAppControlStore.MAX_MESSAGES_PER_5MIN}/5 मिनट) पर रोक रहती है ताकि खाता बंद न हो। पासवर्ड, OTP, PIN, बैंक/कार्ड/भुगतान, 2FA, CAPTCHA और फ़ोन की अनुमति (माइक/कैमरा/लोकेशन) पर ज़ोया तुरंत रुक जाती है।\nईमानदार सीमा: दूसरे ऐप के अंदर बटन दबाने के लिए Direct संस्करण में एक बार Accessibility चालू करना ज़रूरी है; Play संस्करण केवल सुरक्षित ऐप शॉर्टकट और ईमेल/मैप्स ड्राफ़्ट खोलता है।",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary
            )
        }
    }
}
