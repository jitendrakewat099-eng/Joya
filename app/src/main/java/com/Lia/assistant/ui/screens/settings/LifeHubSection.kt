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
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChildCare
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Timer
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
import com.Lia.assistant.core.LifeHubStore
import com.Lia.assistant.core.LifeMode
import com.Lia.assistant.core.LifeProfileConfig
import com.Lia.assistant.ui.components.NovaButton
import com.Lia.assistant.ui.components.NovaButtonStyle
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaSectionHeader
import com.Lia.assistant.ui.components.NovaSettingsRow
import com.Lia.assistant.ui.components.NovaTextField
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaSpacing

@Composable
fun LifeHubSection() {
    val context = LocalContext.current
    val colors = LocalNovaColors.current

    var profile by remember { mutableStateOf(LifeHubStore.loadProfile(context)) }
    var notes by remember { mutableStateOf(LifeHubStore.loadNotes(context)) }
    var shopItems by remember { mutableStateOf(LifeHubStore.loadShopItems(context)) }
    var expenses by remember { mutableStateOf(LifeHubStore.loadExpenses(context)) }
    var udhar by remember { mutableStateOf(LifeHubStore.loadUdhar(context)) }

    var noteDraft by remember { mutableStateOf("") }
    var shopDraft by remember { mutableStateOf("") }
    var findItemDraft by remember { mutableStateOf("") }
    var expenseNoteDraft by remember { mutableStateOf("") }
    var expenseAmtDraft by remember { mutableStateOf("") }
    var statusText by remember { mutableStateOf<String?>(null) }

    fun updateProfile(next: LifeProfileConfig) {
        profile = next
        LifeHubStore.saveProfile(context, next)
    }

    val monthSpent = remember(expenses) {
        val now = System.currentTimeMillis()
        expenses.filter { now - it.timestampMs <= 30L * 86_400_000L }.sumOf { it.amount }
    }

    NovaSectionHeader("रोज़मर्रा जीवन केंद्र (मोड, नोट, घर और हिसाब)")
    NovaGlassCard(elevation = 6.dp) {
        // 1-word Special Life Modes
        Text(
            text = "ख़ास मोड: ${profile.activeMode.labelHindi} — ${profile.activeMode.behaviorHindi}",
            style = MaterialTheme.typography.labelLarge,
            color = colors.textPrimary
        )
        Spacer(Modifier.height(4.dp))
        Row(
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            LifeMode.entries.forEach { mode ->
                FilterChip(
                    selected = profile.activeMode == mode,
                    onClick = {
                        updateProfile(profile.copy(activeMode = mode))
                        statusText = "${mode.labelHindi} मोड चालू हो गया।"
                    },
                    label = { Text(mode.labelHindi) },
                    modifier = Modifier.testTag("life_mode_${mode.key}")
                )
            }
        }

        // Quick Timers & "घर चलो"
        Spacer(Modifier.height(NovaSpacing.xs))
        Row(
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            NovaButton(
                text = "25 मि. फोकस",
                icon = Icons.Default.Timer,
                style = NovaButtonStyle.SECONDARY,
                onClick = {
                    val ok = LifeHubStore.startNamedTimer(context, "फोकस पढ़ाई/काम", 25 * 60)
                    statusText = if (ok) "25 मिनट का फोकस टाइमर खुल गया।" else "टाइमर उपलब्ध नहीं है।"
                },
                testTag = "life_timer_focus"
            )
            NovaButton(
                text = "5 मि. चाय",
                icon = Icons.Default.Timer,
                style = NovaButtonStyle.SECONDARY,
                onClick = {
                    val ok = LifeHubStore.startNamedTimer(context, "चाय का समय", 5 * 60)
                    statusText = if (ok) "5 मिनट का चाय टाइमर खुल गया।" else "टाइमर उपलब्ध नहीं है।"
                },
                testTag = "life_timer_tea"
            )
            NovaButton(
                text = "घर चलो",
                icon = Icons.Default.Home,
                style = NovaButtonStyle.SECONDARY,
                onClick = {
                    val target = profile.homeAddressQuery
                    if (target.isBlank()) {
                        statusText = "आवाज़ से पहले घर का पता बता दीजिए (जैसे 'घर का पता याद रखो ...')।"
                    } else {
                        LifeHubStore.openNavigationOrNearby(context, target)
                        statusText = "घर का रास्ता खुल रहा है।"
                    }
                },
                testTag = "life_go_home"
            )
        }

        // Senior & Child-Safe toggles
        Spacer(Modifier.height(NovaSpacing.xs))
        Box(modifier = Modifier.testTag("life_senior_voice")) {
            NovaSettingsRow(
                icon = Icons.Default.RecordVoiceOver,
                title = "बुज़ुर्गों के लिए धीमी साफ़ आवाज़",
                subtitle = "छोटे, धीरे और स्पष्ट शब्दों में बात करे",
                checked = profile.seniorSlowVoice,
                onCheckedChange = { updateProfile(profile.copy(seniorSlowVoice = it)) }
            )
        }
        Box(modifier = Modifier.testTag("life_child_safe")) {
            NovaSettingsRow(
                icon = Icons.Default.ChildCare,
                title = "बच्चों का सुरक्षित मोड",
                subtitle = "केवल कहानी/पढ़ाई/पहेली — ख़रीदारी या कॉल नहीं",
                checked = profile.childSafeOnly,
                onCheckedChange = { updateProfile(profile.copy(childSafeOnly = it)) }
            )
        }

        // Quick Note
        Spacer(Modifier.height(NovaSpacing.sm))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs)
        ) {
            Icon(Icons.AutoMirrored.Filled.NoteAdd, contentDescription = "नोट", tint = colors.accent, modifier = Modifier.size(18.dp))
            Text("नोट्स (${notes.size})", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs)
        ) {
            NovaTextField(
                value = noteDraft,
                onValueChange = { noteDraft = it },
                placeholder = "नोट लिखें (जैसे ज़रूरी काम)",
                modifier = Modifier
                    .weight(1f)
                    .testTag("life_note_input")
            )
            IconButton(
                onClick = {
                    val t = noteDraft.trim()
                    if (t.isNotEmpty()) {
                        LifeHubStore.addNote(context, t.take(24), t, "सामान्य")
                        notes = LifeHubStore.loadNotes(context)
                        noteDraft = ""
                        statusText = "नोट सहेज लिया।"
                    }
                },
                modifier = Modifier.testTag("life_add_note_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = "नोट जोड़ें", tint = colors.accent, modifier = Modifier.size(22.dp))
            }
        }
        notes.take(3).forEach { n ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.surfaceRaised)
                    .padding(horizontal = NovaSpacing.sm, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("${n.title} (${n.tagColor})", style = MaterialTheme.typography.bodySmall, color = colors.textPrimary, modifier = Modifier.weight(1f))
                IconButton(
                    onClick = { notes = LifeHubStore.removeNote(context, n.id) },
                    modifier = Modifier.testTag("life_del_note_${n.id}")
                ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "नोट हटाएँ", tint = colors.textTertiary, modifier = Modifier.size(18.dp))
                }
            }
        }

        // Smart Categorized Shopping & Item Locator
        Spacer(Modifier.height(NovaSpacing.sm))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs)
        ) {
            Icon(Icons.Default.ShoppingCart, contentDescription = "ख़रीदारी", tint = colors.accent, modifier = Modifier.size(18.dp))
            Text("ख़रीदारी (${shopItems.size}) और सामान खोज", style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs)
        ) {
            NovaTextField(
                value = shopDraft,
                onValueChange = { shopDraft = it },
                placeholder = "सामान जोड़ें (अपने आप सब्ज़ी/राशन बँटेगा)",
                modifier = Modifier
                    .weight(1f)
                    .testTag("life_shop_input")
            )
            IconButton(
                onClick = {
                    val s = shopDraft.trim()
                    if (s.isNotEmpty()) {
                        val (item, freq) = LifeHubStore.addShopItem(context, s)
                        shopItems = LifeHubStore.loadShopItems(context)
                        shopDraft = ""
                        statusText = "'${item.name}' (${item.category}) जुड़ा" + if (freq) " — रोज़ की सूची में रखें?" else "।"
                    }
                },
                modifier = Modifier.testTag("life_add_shop_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = "सामान जोड़ें", tint = colors.accent, modifier = Modifier.size(22.dp))
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs)
        ) {
            NovaTextField(
                value = findItemDraft,
                onValueChange = { findItemDraft = it },
                placeholder = "कहाँ रखा है खोजें (जैसे चाबी)",
                modifier = Modifier
                    .weight(1f)
                    .testTag("life_find_item_input")
            )
            NovaButton(
                text = "खोजें",
                style = NovaButtonStyle.SECONDARY,
                onClick = {
                    val loc = LifeHubStore.findItemLocation(context, findItemDraft)
                    statusText = if (loc != null) "'$findItemDraft' $loc में रखी है।" else "अभी इसकी जगह सेव नहीं है।"
                },
                testTag = "life_find_item_btn"
            )
        }

        // Quick Expense & Udhar summary
        Spacer(Modifier.height(NovaSpacing.sm))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs)
        ) {
            Icon(Icons.Default.AccountBalanceWallet, contentDescription = "हिसाब", tint = colors.accent, modifier = Modifier.size(18.dp))
            Text(
                text = "मासिक ख़र्च: ₹${monthSpent.toInt()} • उधार प्रविष्टियाँ: ${udhar.size}",
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.xs)
        ) {
            NovaTextField(
                value = expenseNoteDraft,
                onValueChange = { expenseNoteDraft = it },
                placeholder = "ख़र्च (जैसे चाय)",
                modifier = Modifier
                    .weight(1f)
                    .testTag("life_exp_note_input")
            )
            NovaTextField(
                value = expenseAmtDraft,
                onValueChange = { expenseAmtDraft = it },
                placeholder = "₹",
                modifier = Modifier
                    .weight(0.45f)
                    .testTag("life_exp_amt_input")
            )
            IconButton(
                onClick = {
                    val amt = expenseAmtDraft.trim().toDoubleOrNull()
                    if (amt != null && amt > 0) {
                        val (e, warn) = LifeHubStore.addExpense(context, expenseNoteDraft.ifBlank { "ख़र्च" }, amt)
                        expenses = LifeHubStore.loadExpenses(context)
                        udhar = LifeHubStore.loadUdhar(context)
                        expenseNoteDraft = ""
                        expenseAmtDraft = ""
                        statusText = "₹${amt.toInt()} (${e.category}) दर्ज।" + (warn?.let { " $it" } ?: "")
                    }
                },
                modifier = Modifier.testTag("life_add_exp_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = "ख़र्च जोड़ें", tint = colors.accent, modifier = Modifier.size(22.dp))
            }
        }

        statusText?.let {
            Spacer(Modifier.height(NovaSpacing.xs))
            Text(text = it, style = MaterialTheme.typography.bodySmall, color = colors.accent)
        }

        // Honest Android boundaries note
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
                text = "ईमानदार सीमा: तबीयत ख़राब होने पर ज़ोया दवा/इलाज नहीं बताती (डॉक्टर से सलाह लेने को कहती है), और पैसे भेजने का काम खुद नहीं करती। स्मार्ट बल्ब/AC के लिए जुड़ा स्मार्ट होम ऐप, जगह वाले रिमाइंडर के लिए बैकग्राउंड लोकेशन, और सटीक क़दम गिनने के लिए Activity Recognition अनुमति ज़रूरी है।",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary
            )
        }
    }
}
