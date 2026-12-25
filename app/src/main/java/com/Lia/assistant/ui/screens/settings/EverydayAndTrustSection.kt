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
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Subtitles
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
import com.Lia.assistant.core.IstTimeHelper
import com.Lia.assistant.core.JoyaActionLogAndMemory
import com.Lia.assistant.core.ShoppingAndExpenseStore
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.ui.components.NovaButton
import com.Lia.assistant.ui.components.NovaButtonStyle
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaSectionHeader
import com.Lia.assistant.ui.components.NovaSettingsRow
import com.Lia.assistant.ui.components.NovaTextField
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.voice.VoiceSessionManager

@Composable
fun EverydayAndTrustSection(appState: NovaAppState) {
    val context = LocalContext.current
    val colors = LocalNovaColors.current
    val todayKey = remember { IstTimeHelper.currentIstJson().optString("date_iso", "") }

    var shopping by remember { mutableStateOf(ShoppingAndExpenseStore.loadShopping(context)) }
    var expenses by remember { mutableStateOf(ShoppingAndExpenseStore.loadExpenses(context)) }
    var actionLogs by remember { mutableStateOf(JoyaActionLogAndMemory.loadActionLogs(context)) }
    val correctionsCount = remember { JoyaActionLogAndMemory.loadCorrections(context).size }
    val diagLine = remember { VoiceSessionManager.getSessionDiagnosticsLine() }

    var showAddShopping by remember { mutableStateOf(false) }
    var showAddExpense by remember { mutableStateOf(false) }
    var itemDraft by remember { mutableStateOf("") }
    var amtDraft by remember { mutableStateOf("") }
    var noteDraft by remember { mutableStateOf("") }

    val todayTotal = remember(expenses, todayKey) {
        ShoppingAndExpenseStore.formatRupees(ShoppingAndExpenseStore.totalForDate(expenses, todayKey))
    }

    NovaSectionHeader("ख़रीदारी की सूची & रोज़ का ख़र्च")
    NovaGlassCard(elevation = 4.dp) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Default.ShoppingCart,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(NovaSpacing.sm))
            Text(
                text = ShoppingAndExpenseStore.summarizeShoppingHindi(shopping),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
        }
        shopping.take(5).forEach { item ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "• ${item.name}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        shopping = ShoppingAndExpenseStore.removeShoppingItem(shopping, item.name)
                        ShoppingAndExpenseStore.saveShopping(context, shopping)
                    },
                    modifier = Modifier.testTag("remove_shop_${item.name}")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Remove ${item.name}",
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(NovaSpacing.xs))
        Row(horizontalArrangement = Arrangement.spacedBy(NovaSpacing.sm)) {
            NovaButton(
                text = "Add Item",
                icon = Icons.Default.Add,
                style = NovaButtonStyle.SECONDARY,
                onClick = {
                    itemDraft = ""
                    showAddShopping = true
                },
                testTag = "add_shopping_item_button"
            )
            NovaButton(
                text = "Log ₹",
                icon = Icons.Default.AccountBalanceWallet,
                style = NovaButtonStyle.SECONDARY,
                onClick = {
                    amtDraft = ""
                    noteDraft = ""
                    showAddExpense = true
                },
                testTag = "add_expense_button"
            )
        }
        Spacer(Modifier.height(NovaSpacing.xs))
        Text(
            text = "आज का कुल ख़र्च: $todayTotal (${expenses.size} रिकॉर्ड · केवल आपके फ़ोन में निजी सेव)",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textTertiary
        )
    }

    NovaSectionHeader("काम का रिकॉर्ड व सत्र जाँच")
    NovaGlassCard(elevation = 4.dp) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector = Icons.Default.History,
                contentDescription = null,
                tint = colors.lagoon,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(NovaSpacing.sm))
            Text(
                text = diagLine,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(NovaSpacing.xs))
        if (actionLogs.isEmpty()) {
            Text(
                text = "अभी कोई हालिया कार्य दर्ज नहीं है। सुधार सीखे गए: $correctionsCount",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        } else {
            actionLogs.take(4).forEach { entry ->
                Text(
                    text = "• ${entry.action}: ${entry.detail}",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(vertical = 1.dp)
                )
            }
        }
    }

    NovaSectionHeader("ड्राइविंग, पहुँच व गोपनीयता")
    NovaGlassCard(elevation = 4.dp) {
        NovaSettingsRow(
            icon = Icons.Default.DirectionsCar,
            title = "Driving Mode",
            subtitle = "Ultra-short hands-free voice replies, zero screen dependence",
            checked = appState.driveModeEnabled,
            onCheckedChange = { appState.applyDriveModeEnabled(it) }
        )
        NovaSettingsRow(
            icon = Icons.Default.Subtitles,
            title = "Large Screen Caption & Muted Reply",
            subtitle = "Shows clear readable text when volume is low or muted",
            checked = appState.textOnlyWhenMuted,
            onCheckedChange = { appState.applyTextOnlyWhenMuted(it) }
        )
        NovaSettingsRow(
            icon = Icons.Default.PrivacyTip,
            title = "Save Conversation Only When On",
            subtitle = "Opt-in privacy: financial & health notes never leave this device",
            checked = appState.saveConversationOptIn,
            onCheckedChange = { appState.applySaveConversationOptIn(it) }
        )
        NovaSettingsRow(
            icon = Icons.Default.DeleteOutline,
            title = "Clear Local Logs & Corrections",
            subtitle = "Erases action log, learned corrections, Q&A cache, and feedback",
            iconTint = colors.error,
            onClick = {
                JoyaActionLogAndMemory.clearAllLocalRecords(context)
                actionLogs = emptyList()
            }
        )
        Text(
            text = "Honest timing note: First-word reply under 500 ms depends on mobile network & cloud latency (local cached/offline answers are instant). Double-socket standby isn't kept open to avoid double API billing.",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textTertiary,
            modifier = Modifier.padding(top = NovaSpacing.xs)
        )
    }

    if (showAddShopping) {
        AlertDialog(
            onDismissRequest = { showAddShopping = false },
            containerColor = colors.surfaceRaised,
            title = { Text("Add Shopping Item", color = colors.textPrimary) },
            text = {
                NovaTextField(
                    value = itemDraft,
                    onValueChange = { itemDraft = it },
                    placeholder = "e.g. दूध, आटा, चाय"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    if (itemDraft.isNotBlank()) {
                        shopping = ShoppingAndExpenseStore.addShoppingItem(shopping, itemDraft)
                        ShoppingAndExpenseStore.saveShopping(context, shopping)
                    }
                    showAddShopping = false
                }) { Text("Save", color = colors.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showAddShopping = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }

    if (showAddExpense) {
        AlertDialog(
            onDismissRequest = { showAddExpense = false },
            containerColor = colors.surfaceRaised,
            title = { Text("Log Daily Expense", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(NovaSpacing.sm)) {
                    NovaTextField(
                        value = amtDraft,
                        onValueChange = { amtDraft = it },
                        placeholder = "Amount (e.g. 120)"
                    )
                    NovaTextField(
                        value = noteDraft,
                        onValueChange = { noteDraft = it },
                        placeholder = "Note (e.g. Auto / Chai)"
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val amt = amtDraft.trim().toDoubleOrNull() ?: 0.0
                    if (amt > 0.0) {
                        expenses = ShoppingAndExpenseStore.addExpense(expenses, amt, noteDraft, todayKey)
                        ShoppingAndExpenseStore.saveExpenses(context, expenses)
                    }
                    showAddExpense = false
                }) { Text("Save", color = colors.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showAddExpense = false }) {
                    Text("Cancel", color = colors.textSecondary)
                }
            }
        )
    }
}
