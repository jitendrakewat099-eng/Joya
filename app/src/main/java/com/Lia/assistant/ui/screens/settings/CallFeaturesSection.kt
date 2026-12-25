package com.Lia.assistant.ui.screens.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Wifi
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
import com.Lia.assistant.action.CommIntents
import com.Lia.assistant.core.CallAssistantConfig
import com.Lia.assistant.core.CallAssistantStore
import com.Lia.assistant.ui.components.NovaButton
import com.Lia.assistant.ui.components.NovaButtonStyle
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaSectionHeader
import com.Lia.assistant.ui.components.NovaSettingsRow
import com.Lia.assistant.ui.components.NovaTextField
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaSpacing

@Composable
fun CallFeaturesSection() {
    val context = LocalContext.current
    val colors = LocalNovaColors.current

    var config by remember { mutableStateOf(CallAssistantStore.loadConfig(context)) }
    var reports by remember { mutableStateOf(CallAssistantStore.loadReports(context)) }
    var callLater by remember { mutableStateOf(CallAssistantStore.loadCallLater(context)) }
    var vipDraft by remember { mutableStateOf("") }
    var activeListTab by remember { mutableStateOf("vip") }
    var statusText by remember { mutableStateOf<String?>(null) }

    fun updateConfig(next: CallAssistantConfig) {
        config = next
        CallAssistantStore.saveConfig(context, next)
    }

    val unreadCount = remember(reports) { reports.count { !it.isRead } }

    NovaSectionHeader("कॉल के फ़ीचर और कॉल सँभालना")
    NovaGlassCard(elevation = 6.dp) {
        // Emergency 112 & Last-number redial row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs)
        ) {
            NovaButton(
                text = "112 आपातकाल",
                icon = Icons.Default.Call,
                style = NovaButtonStyle.PRIMARY,
                onClick = {
                    CommIntents.placeCallOrDial(context, CallAssistantStore.EMERGENCY_NUMBER_INDIA)
                    statusText = "आपातकालीन नंबर 112 लगाया जा रहा है।"
                },
                testTag = "call_emergency_112_button"
            )
            if (config.lastDialedNumber.isNotBlank()) {
                NovaButton(
                    text = "दोबारा: ${config.lastDialedName.ifBlank { config.lastDialedNumber }.take(14)}",
                    icon = Icons.Default.Replay,
                    style = NovaButtonStyle.SECONDARY,
                    onClick = {
                        CommIntents.placeCallOrDial(context, config.lastDialedNumber)
                        statusText = "${config.lastDialedName.ifBlank { config.lastDialedNumber }} को दोबारा कॉल लगाई जा रही है।"
                    },
                    testTag = "call_redial_last_button"
                )
            }
        }

        statusText?.let {
            Spacer(Modifier.height(NovaSpacing.xs))
            Text(text = it, style = MaterialTheme.typography.bodySmall, color = colors.accent)
        }

        // Answer-For-Me mode ("मेरी जगह कॉल सँभालो")
        Spacer(Modifier.height(NovaSpacing.xs))
        NovaSettingsRow(
            icon = Icons.Default.PhoneInTalk,
            title = "मेरी जगह कॉल सँभालो",
            subtitle = "शुरुआत में साफ़ बताएगी: \"${CallAssistantStore.buildAnswerForMeGreetingHindi()}\"",
            checked = config.answerForMeEnabled,
            onCheckedChange = { updateConfig(config.copy(answerForMeEnabled = it)) }
        )
        if (config.answerForMeEnabled) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs),
                modifier = Modifier.fillMaxWidth()
            ) {
                listOf(10, 15, 20).forEach { mins ->
                    FilterChip(
                        selected = config.answerMaxMinutes == mins,
                        onClick = { updateConfig(config.copy(answerMaxMinutes = mins)) },
                        label = { Text("अधिकतम $mins मिनट") },
                        modifier = Modifier.testTag("call_max_${mins}m_chip")
                    )
                }
            }
        }

        // Special Call Modes
        NovaSettingsRow(
            icon = Icons.Default.RecordVoiceOver,
            title = "बुज़ुर्ग कॉल मोड",
            subtitle = "बड़ी आवाज़, धीमी गति और एक-एक कदम की मदद",
            checked = config.seniorCallMode,
            onCheckedChange = { updateConfig(config.copy(seniorCallMode = it)) }
        )
        NovaSettingsRow(
            icon = Icons.Default.DirectionsCar,
            title = "गाड़ी चलाते समय हैंड्स-फ़्री",
            subtitle = "सिर्फ़ आवाज़ से उठाने-काटने का सुझाव, लंबी बात से बचाव",
            checked = config.driveHandsFreeOnly,
            onCheckedChange = { updateConfig(config.copy(driveHandsFreeOnly = it)) }
        )
        NovaSettingsRow(
            icon = Icons.Default.ChildCare,
            title = "बच्चों का सुरक्षित कॉल मोड",
            subtitle = "केवल तय (VIP) लोगों को ही कॉल लगाने की अनुमति",
            checked = config.childSafeOnlyAllowed,
            onCheckedChange = { updateConfig(config.copy(childSafeOnlyAllowed = it)) }
        )

        // VIP / Office / Child-safe caller lists
        Spacer(Modifier.height(NovaSpacing.sm))
        Row(
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            listOf(
                "vip" to "ख़ास (VIP)",
                "office" to "दफ़्तर चेतावनी",
                "child" to "बच्चों की सूची"
            ).forEach { (key, label) ->
                FilterChip(
                    selected = activeListTab == key,
                    onClick = { activeListTab = key },
                    label = { Text(label) },
                    modifier = Modifier.testTag("call_list_tab_$key")
                )
            }
        }
        val currentList = when (activeListTab) {
            "office" -> config.officeCallers
            "child" -> config.childAllowedCallers
            else -> config.vipCallers
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs)
        ) {
            NovaTextField(
                value = vipDraft,
                onValueChange = { vipDraft = it },
                placeholder = when (activeListTab) {
                    "office" -> "दफ़्तर संपर्क जोड़ें"
                    "child" -> "बच्चों के लिए सुरक्षित नाम"
                    else -> "नाम जोड़ें (जैसे माँ, पापा)"
                },
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = {
                    val clean = vipDraft.trim()
                    if (clean.isNotEmpty()) {
                        val updated = (currentList + clean).distinct()
                        val nextCfg = when (activeListTab) {
                            "office" -> config.copy(officeCallers = updated)
                            "child" -> config.copy(childAllowedCallers = updated)
                            else -> config.copy(vipCallers = updated)
                        }
                        updateConfig(nextCfg)
                        vipDraft = ""
                    }
                },
                modifier = Modifier.testTag("call_add_vip_button")
            ) {
                Icon(Icons.Default.PersonAdd, contentDescription = "संपर्क जोड़ें", tint = colors.accent, modifier = Modifier.size(22.dp))
            }
        }
        if (currentList.isNotEmpty()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                currentList.forEach { name ->
                    FilterChip(
                        selected = true,
                        onClick = {
                            val filtered = currentList.filterNot { it == name }
                            val nextCfg = when (activeListTab) {
                                "office" -> config.copy(officeCallers = filtered)
                                "child" -> config.copy(childAllowedCallers = filtered)
                                else -> config.copy(vipCallers = filtered)
                            }
                            updateConfig(nextCfg)
                        },
                        label = { Text(name) },
                        trailingIcon = {
                            Icon(Icons.Default.Close, contentDescription = "हटाएँ", modifier = Modifier.size(16.dp))
                        }
                    )
                }
            }
        }

        // Callback-later queue ("बाद में बात करूँगा")
        if (callLater.isNotEmpty()) {
            Spacer(Modifier.height(NovaSpacing.sm))
            Text(
                text = "बाद में कॉल करने की सूची (${callLater.size})",
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary
            )
            Column(verticalArrangement = Arrangement.spacedBy(NovaSpacing.xs)) {
                callLater.take(5).forEach { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceRaised)
                            .padding(horizontal = NovaSpacing.sm, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.name, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                            if (entry.note.isNotBlank()) {
                                Text(entry.note, style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                            }
                        }
                        IconButton(
                            onClick = {
                                CallAssistantStore.openCallSystemScreen(
                                    context,
                                    "calendar_reminder",
                                    title = "${entry.name} को कॉल",
                                    notes = entry.note
                                )
                            },
                            modifier = Modifier.testTag("call_later_calendar_${entry.id}")
                        ) {
                            Icon(Icons.Default.Event, contentDescription = "कैलेंडर में रिमाइंडर जोड़ें", tint = colors.accent, modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = { callLater = CallAssistantStore.removeCallLater(context, entry.id) },
                            modifier = Modifier.testTag("call_later_remove_${entry.id}")
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = "हटाएँ", tint = colors.textTertiary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // Post-call reports ("कौन-कौन से कॉल आए")
        Spacer(Modifier.height(NovaSpacing.sm))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "कॉल रिपोर्ट (अपठित: $unreadCount)",
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary
            )
            Row {
                if (unreadCount > 0) {
                    IconButton(
                        onClick = { reports = CallAssistantStore.markAllReportsRead(context) },
                        modifier = Modifier.testTag("call_reports_mark_read")
                    ) {
                        Icon(Icons.Default.DoneAll, contentDescription = "सब पढ़ लिया", tint = colors.accent, modifier = Modifier.size(20.dp))
                    }
                }
                if (reports.isNotEmpty()) {
                    IconButton(
                        onClick = {
                            CallAssistantStore.clearReports(context)
                            reports = emptyList()
                            statusText = "सारी कॉल रिपोर्ट मिटा दी गई हैं।"
                        },
                        modifier = Modifier.testTag("call_reports_clear")
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "रिपोर्ट मिटाएँ", tint = colors.error, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
        if (reports.isEmpty()) {
            Text(
                text = "अभी कोई कॉल रिपोर्ट सेव नहीं है।",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(NovaSpacing.xs)) {
                reports.take(4).forEach { r ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceRaised)
                            .border(
                                1.dp,
                                if (r.isUrgent || r.needsAction) colors.warning.copy(alpha = 0.6f) else colors.surfaceBorder,
                                RoundedCornerShape(10.dp)
                            )
                            .padding(NovaSpacing.sm)
                    ) {
                        Text(
                            text = CallAssistantStore.buildCompactReportHindi(r),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textPrimary
                        )
                    }
                }
            }
        }

        // System call settings shortcuts
        Spacer(Modifier.height(NovaSpacing.sm))
        Row(
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            NovaButton(
                text = "कॉल सेटिंग्स",
                icon = Icons.Default.Settings,
                style = NovaButtonStyle.SECONDARY,
                onClick = { CallAssistantStore.openCallSystemScreen(context, "call_settings") },
                testTag = "call_open_settings"
            )
            NovaButton(
                text = "घंटी (Ringtone)",
                icon = Icons.Default.Notifications,
                style = NovaButtonStyle.SECONDARY,
                onClick = { CallAssistantStore.openCallSystemScreen(context, "ringtone") },
                testTag = "call_open_ringtone"
            )
            NovaButton(
                text = "कॉल इतिहास",
                icon = Icons.Default.History,
                style = NovaButtonStyle.SECONDARY,
                onClick = { CallAssistantStore.openCallSystemScreen(context, "call_log") },
                testTag = "call_open_history"
            )
            NovaButton(
                text = "Wi-Fi कॉलिंग",
                icon = Icons.Default.Wifi,
                style = NovaButtonStyle.SECONDARY,
                onClick = { CallAssistantStore.openCallSystemScreen(context, "wifi_calling") },
                testTag = "call_open_wifi_calling"
            )
        }

        Text(
            text = "सीमा सूचना: सामान्य Android ऐप सेल्यूलर कॉल के अंदर सीधे AI आवाज़ नहीं डाल सकते (इसके लिए Default Dialer InCallService चाहिए), और WhatsApp/Telegram जैसी ऐप कॉल के अंदर की बातचीत सुनना या बोलना बंद रहता है। कॉल रिकॉर्डिंग केवल सामने वाले की मंज़ूरी से और फ़ोन/क्षेत्र के नियमों के भीतर ही करें।",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textTertiary,
            modifier = Modifier.padding(top = NovaSpacing.sm)
        )
    }
}
