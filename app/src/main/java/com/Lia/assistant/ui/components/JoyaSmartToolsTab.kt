package com.Lia.assistant.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Lia.assistant.core.JoyaSmartToolsMath
import com.Lia.assistant.core.LayeredMemoryStore
import com.Lia.assistant.core.UnitConvertMode
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.voice.GeminiLiveClient
import com.Lia.assistant.voice.GeminiTextClient
import com.Lia.assistant.voice.LocalTtsFallback
import com.Lia.assistant.voice.VoiceSessionManager
import kotlin.random.Random

/**
 * Real, working everyday tools inside Joya Power Hub:
 * 1) Single-API-Key All-Model Auto-Switch Monitor + instant switch & Boss voice test
 * 2) Safe offline Calculator + Discount / GST / Bill Split
 * 3) Unit Converter
 * 4) Cryptographic Password Generator + 1-tap Copy
 * 5) Spoken Coin Flip / Dice / Decision Helper
 */
@Composable
fun JoyaSmartToolsTab() {
    val context = LocalContext.current
    val colors = LocalNovaColors.current
    val activeLiveModel by VoiceSessionManager.activeLiveModel.collectAsStateWithLifecycle()

    var exprInput by remember { mutableStateOf("") }
    var exprResult by remember { mutableStateOf("") }

    var amountInput by remember { mutableStateOf("1000") }
    var secondInput by remember { mutableStateOf("18") }
    var financeResult by remember { mutableStateOf("") }

    var unitInput by remember { mutableStateOf("10") }
    var unitModeIdx by remember { mutableStateOf(0) }
    val currentUnitMode = UnitConvertMode.entries[unitModeIdx % UnitConvertMode.entries.size]

    var password by remember { mutableStateOf(JoyaSmartToolsMath.generatePassword(14, true)) }
    var copiedMsg by remember { mutableStateOf("") }

    var decisionText by remember { mutableStateOf("टॉस या डाइस दबाओ बॉस!") }

    var wbKeyword by remember { mutableStateOf("") }
    var wbFact by remember { mutableStateOf("") }
    var wbEntries by remember { mutableStateOf(LayeredMemoryStore.loadEntries(context)) }
    var l1Preview by remember { mutableStateOf(LayeredMemoryStore.loadL1(context)) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // 1) 1-API-Key All-Models Auto-Switch Card
        NovaGlassCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Bolt, contentDescription = null, tint = colors.accent)
                Text(
                    text = "1 API Key • सभी मॉडल ऑटो-स्विच",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Live (${GeminiLiveClient.LIVE_MODEL_CHAIN.size}): ${activeLiveModel.removePrefix("models/")}\n" +
                    "Chat (${GeminiTextClient.TEXT_MODEL_CHAIN.size}): ${GeminiTextClient.TEXT_MODEL_CHAIN.take(4).joinToString(" → ")}…",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                NovaButton(
                    text = "अगला मॉडल",
                    icon = Icons.Default.Refresh,
                    style = NovaButtonStyle.PRIMARY,
                    onClick = {
                        val next = VoiceSessionManager.switchLiveModelNow(context).removePrefix("models/")
                        LocalTtsFallback.speak(context, "बॉस, अब $next मॉडल चालू कर रही हूँ।")
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tools_switch_model_btn")
                )
                NovaButton(
                    text = "बॉस टेस्ट",
                    icon = Icons.Default.VolumeUp,
                    style = NovaButtonStyle.SECONDARY,
                    onClick = {
                        LocalTtsFallback.speak(
                            context,
                            "हाँ बॉस, बोलो! मेरी आवाज़ बिल्कुल साफ़ आ रही है और एक ही चाबी से सारे मॉडल तैयार हैं।"
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tools_boss_voice_test_btn")
                )
            }
        }

        // 2) Instant Offline Calculator
        NovaGlassCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Calculate, contentDescription = null, tint = colors.accent)
                Text(
                    text = "तुरंत कैलकुलेटर (ऑफ़लाइन)",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
            }
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = exprInput,
                onValueChange = {
                    exprInput = it
                    val v = JoyaSmartToolsMath.evaluateExpression(it)
                    exprResult = if (v != null) "= $v" else ""
                },
                label = { Text("जैसे: (250+150)*2/5") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tools_calc_input")
            )
            if (exprResult.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = exprResult,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = colors.accent
                )
            }
        }

        // 3) Discount / GST / Bill Split
        NovaGlassCard {
            Text(
                text = "GST • डिस्काउंट • बिल बाँटें",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = amountInput,
                    onValueChange = { amountInput = it },
                    label = { Text("रकम (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = secondInput,
                    onValueChange = { secondInput = it },
                    label = { Text("% / लोग") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                NovaButton(
                    text = "GST",
                    style = NovaButtonStyle.SECONDARY,
                    onClick = {
                        val a = amountInput.toDoubleOrNull() ?: 0.0
                        val r = secondInput.toDoubleOrNull() ?: 0.0
                        val res = JoyaSmartToolsMath.calculateGst(a, r)
                        financeResult = "GST ₹${res.gstAmount} • कुल ₹${res.totalAmount}"
                    },
                    modifier = Modifier.weight(1f).testTag("tools_gst_btn")
                )
                NovaButton(
                    text = "छूट",
                    style = NovaButtonStyle.SECONDARY,
                    onClick = {
                        val a = amountInput.toDoubleOrNull() ?: 0.0
                        val r = secondInput.toDoubleOrNull() ?: 0.0
                        val res = JoyaSmartToolsMath.calculateDiscount(a, r)
                        financeResult = "बचत ₹${res.savedAmount} • देना ₹${res.finalPrice}"
                    },
                    modifier = Modifier.weight(1f).testTag("tools_discount_btn")
                )
                NovaButton(
                    text = "बिल बाँटो",
                    style = NovaButtonStyle.SECONDARY,
                    onClick = {
                        val a = amountInput.toDoubleOrNull() ?: 0.0
                        val p = secondInput.toIntOrNull()?.coerceAtLeast(1) ?: 1
                        val res = JoyaSmartToolsMath.calculateBillSplit(a, p)
                        financeResult = "$p लोगों में ₹${res.perPerson} हर किसी का"
                    },
                    modifier = Modifier.weight(1f).testTag("tools_split_btn")
                )
            }
            if (financeResult.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = financeResult,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.accent
                )
            }
        }

        // 4) Unit Converter
        NovaGlassCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = colors.accent)
                Text(
                    text = "यूनिट कन्वर्टर: ${currentUnitMode.label}",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = unitInput,
                    onValueChange = { unitInput = it },
                    label = { Text(currentUnitMode.fromUnit) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                NovaButton(
                    text = "बदलो",
                    style = NovaButtonStyle.SECONDARY,
                    onClick = { unitModeIdx = (unitModeIdx + 1) % UnitConvertMode.entries.size },
                    modifier = Modifier.testTag("tools_unit_cycle_btn")
                )
            }
            val parsedUnit = unitInput.toDoubleOrNull()
            if (parsedUnit != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "= ${JoyaSmartToolsMath.convertUnit(parsedUnit, currentUnitMode)} ${currentUnitMode.toUnit}",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.accent
                )
            }
        }

        // 5) Strong Password Generator
        NovaGlassCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Key, contentDescription = null, tint = colors.accent)
                Text(
                    text = "मज़बूत पासवर्ड जनरेटर",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = password,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                color = colors.textPrimary
            )
            if (copiedMsg.isNotEmpty()) {
                Text(text = copiedMsg, style = MaterialTheme.typography.labelSmall, color = colors.success)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NovaButton(
                    text = "नया बनाओ",
                    icon = Icons.Default.Refresh,
                    style = NovaButtonStyle.SECONDARY,
                    onClick = {
                        password = JoyaSmartToolsMath.generatePassword(14, true)
                        copiedMsg = ""
                    },
                    modifier = Modifier.weight(1f).testTag("tools_pwd_regen_btn")
                )
                NovaButton(
                    text = "कॉपी करो",
                    icon = Icons.Default.ContentCopy,
                    style = NovaButtonStyle.PRIMARY,
                    onClick = {
                        val cm = context.getSystemService(ClipboardManager::class.java)
                        cm?.setPrimaryClip(ClipData.newPlainText("Joya Password", password))
                        copiedMsg = "कॉपी हो गया बॉस!"
                    },
                    modifier = Modifier.weight(1f).testTag("tools_pwd_copy_btn")
                )
            }
        }

        // 6) Quick Coin Toss / Dice / Decision Helper
        NovaGlassCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Casino, contentDescription = null, tint = colors.accent)
                Text(
                    text = decisionText,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NovaButton(
                    text = "सिक्का उछालो",
                    style = NovaButtonStyle.SECONDARY,
                    onClick = {
                        val out = if (Random.nextBoolean()) "हेड (चित)" else "टेल (पट)"
                        decisionText = "नतीजा: $out"
                        LocalTtsFallback.speak(context, "बॉस, सिक्के में $out आया है।")
                    },
                    modifier = Modifier.weight(1f).testTag("tools_coin_btn")
                )
                NovaButton(
                    text = "डाइस (1-6)",
                    style = NovaButtonStyle.SECONDARY,
                    onClick = {
                        val roll = Random.nextInt(1, 7)
                        decisionText = "डाइस: $roll"
                        LocalTtsFallback.speak(context, "बॉस, डाइस में $roll आया है।")
                    },
                    modifier = Modifier.weight(1f).testTag("tools_dice_btn")
                )
            }
        }

        // 7) L1/L2 DMAE Worldbook Memory Manager
        NovaGlassCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Memory, contentDescription = null, tint = colors.accent)
                Text(
                    text = "L1/L2 Worldbook Memory (${wbEntries.size})",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "समान keyword पर पुराना fact अपने आप अपडेट होता है।",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = wbKeyword,
                onValueChange = { wbKeyword = it },
                label = { Text("Keyword (जैसे: coffee, project)") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("worldbook_keyword_input")
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = wbFact,
                onValueChange = { wbFact = it },
                label = { Text("Fact / Preference") },
                maxLines = 2,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("worldbook_fact_input")
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NovaButton(
                    text = "सेव / अपडेट",
                    style = NovaButtonStyle.PRIMARY,
                    onClick = {
                        val updated = LayeredMemoryStore.upsertEntry(
                            context = context,
                            keyword = wbKeyword,
                            fact = wbFact,
                            category = "Worldbook",
                            priority = 7
                        )
                        wbEntries = updated
                        wbKeyword = ""
                        wbFact = ""
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("worldbook_save_btn")
                )
                if (l1Preview.isNotBlank()) {
                    NovaButton(
                        text = "L1 साफ़",
                        style = NovaButtonStyle.SECONDARY,
                        onClick = {
                            LayeredMemoryStore.saveL1(context, "")
                            l1Preview = ""
                        },
                        modifier = Modifier.testTag("worldbook_clear_l1_btn")
                    )
                }
            }
            if (l1Preview.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "L1: ${l1Preview.take(120)}${if (l1Preview.length > 120) "…" else ""}",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary
                )
            }
            wbEntries.take(8).forEach { entry ->
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${entry.keyword} · p${entry.priority}",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = colors.accent
                        )
                        Text(
                            text = entry.fact,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textPrimary
                        )
                    }
                    IconButton(
                        onClick = {
                            wbEntries = LayeredMemoryStore.removeEntry(context, entry.id)
                        },
                        modifier = Modifier.testTag("worldbook_delete_${entry.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete ${entry.keyword}",
                            tint = colors.textSecondary
                        )
                    }
                }
            }
        }
    }
}
