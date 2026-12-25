package com.Lia.assistant.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Rule
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Wifi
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
import com.Lia.assistant.core.ConnectionLogStore
import com.Lia.assistant.core.IstTimeHelper
import com.Lia.assistant.core.UserDoNotRulesStore
import com.Lia.assistant.ui.components.NovaButton
import com.Lia.assistant.ui.components.NovaButtonStyle
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaSectionHeader
import com.Lia.assistant.ui.components.NovaTextField
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.voice.NetworkResilience

@Composable
fun ConnectionAndRulesSection() {
    val context = LocalContext.current
    val colors = LocalNovaColors.current
    val todayKey = remember { IstTimeHelper.currentIstJson().optString("date_iso", "") }

    var events by remember { mutableStateOf(ConnectionLogStore.load(context)) }
    var rules by remember { mutableStateOf(UserDoNotRulesStore.load(context)) }
    val networkLabel = remember { NetworkResilience.networkTypeLabel(context) }
    val todayReport = remember(events, todayKey) {
        ConnectionLogStore.buildTodayReportHindi(events, todayKey)
    }

    var showAddRule by remember { mutableStateOf(false) }
    var ruleDraft by remember { mutableStateOf("") }

    NovaSectionHeader("कनेक्शन रिपोर्ट व मेरी सीमाएँ")
    NovaGlassCard(elevation = 4.dp) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Default.Wifi,
                contentDescription = null,
                tint = colors.lagoon,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(NovaSpacing.sm))
            Text(
                text = "नेटवर्क: $networkLabel",
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            if (events.isNotEmpty()) {
                IconButton(
                    onClick = {
                        ConnectionLogStore.clear(context)
                        events = emptyList()
                    },
                    modifier = Modifier.testTag("clear_connection_log_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Clear disconnect log",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(NovaSpacing.xs))
        Text(
            text = todayReport,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            modifier = Modifier.testTag("connection_today_report")
        )

        Spacer(Modifier.height(NovaSpacing.md))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Rule,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(NovaSpacing.sm))
            Text(
                text = "\"ऐसा मत करो\" नियम (${rules.size})",
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(NovaSpacing.xs))
        if (rules.isEmpty()) {
            Text(
                text = "अभी कोई व्यक्तिगत नियम सेव नहीं है। बोलकर कहें \"ऐसा मत करो\" या नीचे जोड़ें।",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        } else {
            rules.take(6).forEachIndexed { idx, rule ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "• $rule",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            rules = UserDoNotRulesStore.delete(context, rule)
                        },
                        modifier = Modifier.testTag("remove_user_rule_$idx")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Remove rule",
                            tint = colors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(NovaSpacing.xs))
        Row(horizontalArrangement = Arrangement.spacedBy(NovaSpacing.sm)) {
            NovaButton(
                text = "Add Rule",
                icon = Icons.Default.Add,
                style = NovaButtonStyle.SECONDARY,
                onClick = {
                    ruleDraft = ""
                    showAddRule = true
                },
                testTag = "add_user_rule_button"
            )
        }
        Text(
            text = "सीमा सूचना: ऐप के अंदर ऑफ़लाइन न्यूरल वेक-वर्ड/वॉइसप्रिंट मॉडल शामिल नहीं है, और Android सामान्य ऐप्स को Wi-Fi अपने आप बंद करके मोबाइल डेटा पर स्विच करने की अनुमति नहीं देता — नेटवर्क बदलते ही जोया तुरंत चुपचाप दोबारा जुड़ती है।",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textTertiary,
            modifier = Modifier.padding(top = NovaSpacing.sm)
        )
    }

    if (showAddRule) {
        AlertDialog(
            onDismissRequest = { showAddRule = false },
            containerColor = colors.surfaceRaised,
            title = { Text("Add \"ऐसा मत करो\" Rule", color = colors.textPrimary) },
            text = {
                NovaTextField(
                    value = ruleDraft,
                    onValueChange = { ruleDraft = it },
                    placeholder = "उदाहरण: बिना पूछे मैसेज मत भेजो"
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (ruleDraft.trim().length >= 3) {
                            rules = UserDoNotRulesStore.save(context, ruleDraft)
                        }
                        showAddRule = false
                    },
                    modifier = Modifier.testTag("save_user_rule_confirm")
                ) { Text("Save", color = colors.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showAddRule = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }
}
