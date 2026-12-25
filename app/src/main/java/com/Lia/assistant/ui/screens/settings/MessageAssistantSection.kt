package com.Lia.assistant.ui.screens.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MarkEmailUnread
import androidx.compose.material.icons.filled.NightlightRound
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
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
import com.Lia.assistant.core.AssistantReplyTone
import com.Lia.assistant.core.IstTimeHelper
import com.Lia.assistant.core.MessageAssistantStore
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.ui.components.NovaButton
import com.Lia.assistant.ui.components.NovaButtonStyle
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaSectionHeader
import com.Lia.assistant.ui.components.NovaSettingsRow
import com.Lia.assistant.ui.components.NovaTextField
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaSpacing

@Composable
fun MessageAssistantSection(appState: NovaAppState) {
    val context = LocalContext.current
    val colors = LocalNovaColors.current
    val todayKey = remember { IstTimeHelper.currentIstJson().optString("date_iso", "") }

    var config by remember { mutableStateOf(MessageAssistantStore.loadConfig(context)) }
    var reports by remember { mutableStateOf(MessageAssistantStore.loadReports(context)) }
    var searchQuery by remember { mutableStateOf("") }
    var ruleDialogType by remember { mutableStateOf<String?>(null) }
    var ruleDraft by remember { mutableStateOf("") }

    fun updateConfig(next: com.Lia.assistant.core.MessageAssistantConfig) {
        config = next
        MessageAssistantStore.saveConfig(context, next)
    }

    val supportedReplyApps = remember {
        listOf("WhatsApp", "WhatsApp Business", "Telegram", "SMS", "Messenger", "Instagram", "YouTube")
    }
    val filteredReports = remember(reports, searchQuery) {
        MessageAssistantStore.searchReports(reports, searchQuery)
    }
    val dailySummary = remember(reports, todayKey) {
        MessageAssistantStore.buildDailySummaryHindi(reports, todayKey)
    }

    NovaSectionHeader("जवाब देने वाला असिस्टेंट (5–10 मिनट)")
    NovaGlassCard(elevation = 4.dp) {
        NovaSettingsRow(
            icon = Icons.AutoMirrored.Filled.Reply,
            title = "मैसेज असिस्टेंट (Away Reply)",
            subtitle = "जितेंद्र जी के व्यस्त होने पर 5–10 मिनट संभाले और सार दे",
            checked = appState.awayModeEnabled && appState.whatsappAutoReplyEnabled,
            onCheckedChange = { enabled ->
                appState.applyAwayModeEnabled(enabled)
                appState.applyWhatsAppAutoReplyEnabled(enabled)
                if (!enabled) MessageAssistantStore.resetSessionsForOwnerReturn()
            }
        )

        Spacer(Modifier.height(NovaSpacing.xs))
        Text(
            text = "बातचीत का समय व लहज़ा",
            style = MaterialTheme.typography.labelLarge,
            color = colors.textPrimary
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.sm),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            listOf(5, 7, 10).forEach { mins ->
                FilterChip(
                    selected = config.sessionMinutes == mins,
                    onClick = { updateConfig(config.copy(sessionMinutes = mins)) },
                    label = { Text("$mins मिनट") },
                    modifier = Modifier.testTag("msg_window_${mins}_chip")
                )
            }
            AssistantReplyTone.entries.forEach { tone ->
                FilterChip(
                    selected = config.tone == tone,
                    onClick = { updateConfig(config.copy(tone = tone)) },
                    label = { Text(tone.labelHindi) },
                    modifier = Modifier.testTag("msg_tone_${tone.name.lowercase()}_chip")
                )
            }
        }

        Spacer(Modifier.height(NovaSpacing.xs))
        Text(
            text = "जिन ऐप पर जवाब की अनुमति है (बैंक/UPI/OTP पर कभी जवाब नहीं)",
            style = MaterialTheme.typography.labelLarge,
            color = colors.textPrimary
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            supportedReplyApps.forEach { appName ->
                val allowed = appName in config.allowedApps
                FilterChip(
                    selected = allowed,
                    onClick = {
                        val nextApps = if (allowed) config.allowedApps - appName else config.allowedApps + appName
                        updateConfig(config.copy(allowedApps = nextApps))
                    },
                    label = { Text(appName) },
                    modifier = Modifier.testTag("msg_app_chip_${appName.lowercase().replace(" ", "_")}")
                )
            }
        }

        NovaSettingsRow(
            icon = Icons.Default.Security,
            title = "अजनबी नंबरों को जवाब दें",
            subtitle = "बंद रहने पर अजनबी नंबर का जवाब नहीं जाएगा, केवल चेतावनी मिलेगी",
            checked = config.allowStrangers,
            onCheckedChange = { updateConfig(config.copy(allowStrangers = it)) }
        )
        NovaSettingsRow(
            icon = Icons.Default.NightlightRound,
            title = "रात में केवल ज़रूरी अलर्ट",
            subtitle = "10 बजे से सुबह 6 बजे तक केवल तुरंत/बैंक/धमकी संदेश सुनाएँ",
            checked = config.sleepUrgentOnly,
            onCheckedChange = { updateConfig(config.copy(sleepUrgentOnly = it)) }
        )

        Spacer(Modifier.height(NovaSpacing.xs))
        Row(horizontalArrangement = Arrangement.spacedBy(NovaSpacing.sm)) {
            NovaButton(
                text = "VIP (${config.vipSenders.size})",
                icon = Icons.Default.Add,
                style = NovaButtonStyle.SECONDARY,
                onClick = {
                    ruleDraft = ""
                    ruleDialogType = "vip"
                },
                testTag = "add_msg_vip_button"
            )
            NovaButton(
                text = "Blocked (${config.blockedSenders.size})",
                icon = Icons.Default.Add,
                style = NovaButtonStyle.SECONDARY,
                onClick = {
                    ruleDraft = ""
                    ruleDialogType = "blocked"
                },
                testTag = "add_msg_blocked_button"
            )
        }
    }

    NovaSectionHeader("संदेश रिपोर्ट (5-लाइन सार)")
    NovaGlassCard(elevation = 4.dp) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Default.MarkEmailUnread,
                contentDescription = null,
                tint = colors.lagoon,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(NovaSpacing.sm))
            Text(
                text = dailySummary,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textPrimary,
                modifier = Modifier
                    .weight(1f)
                    .testTag("msg_assistant_daily_summary")
            )
            if (reports.isNotEmpty()) {
                IconButton(
                    onClick = {
                        MessageAssistantStore.clearReports(context)
                        reports = emptyList()
                    },
                    modifier = Modifier.testTag("clear_msg_reports_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Clear message reports",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(NovaSpacing.xs))
        NovaTextField(
            value = searchQuery,
            onValueChange = { searchQuery = it },
            placeholder = "नाम, ऐप या तारीख़ खोजें..."
        )
        Spacer(Modifier.height(NovaSpacing.xs))
        if (filteredReports.isEmpty()) {
            Text(
                text = "अभी कोई संदेश रिपोर्ट सेव नहीं है।",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(NovaSpacing.sm)) {
                filteredReports.take(4).forEach { entry ->
                    Text(
                        text = MessageAssistantStore.buildCompactSummaryHindi(entry),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        modifier = Modifier.padding(vertical = 2.dp)
                    )
                }
            }
        }
        Text(
            text = "सीमा सूचना: Play संस्करण में नोटिफ़िकेशन पढ़ने/ऑटो-जवाब की अनुमति नहीं है (यह केवल Direct संस्करण में एक बार अनुमति देने पर चलता है)। जिन ऐप के नोटिफ़िकेशन में Reply बटन नहीं होता (जैसे YouTube/Facebook कमेंट), उनका केवल सार बनता है। नीला निशान (read receipt) WhatsApp खुद नियंत्रित करता है।",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textTertiary,
            modifier = Modifier.padding(top = NovaSpacing.sm)
        )
    }

    if (ruleDialogType != null) {
        val isVip = ruleDialogType == "vip"
        AlertDialog(
            onDismissRequest = { ruleDialogType = null },
            containerColor = colors.surfaceRaised,
            title = {
                Text(
                    if (isVip) "VIP व्यक्ति जोड़ें" else "रोके गए व्यक्ति जोड़ें",
                    color = colors.textPrimary
                )
            },
            text = {
                NovaTextField(
                    value = ruleDraft,
                    onValueChange = { ruleDraft = it },
                    placeholder = "नाम या नंबर लिखें"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val clean = ruleDraft.trim()
                        if (clean.isNotEmpty()) {
                            updateConfig(
                                if (isVip) config.copy(vipSenders = (config.vipSenders + clean).distinct())
                                else config.copy(blockedSenders = (config.blockedSenders + clean).distinct())
                            )
                        }
                        ruleDialogType = null
                    },
                    modifier = Modifier.testTag("save_msg_rule_dialog_confirm")
                ) { Text("Save", color = colors.accent) }
            },
            dismissButton = {
                TextButton(onClick = { ruleDialogType = null }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }
}
