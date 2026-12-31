package com.Lia.assistant.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MarkChatRead
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Lia.assistant.core.JoyaPatternLockStore
import com.Lia.assistant.core.JoyaStoryCategory
import com.Lia.assistant.core.JoyaStoryLibrary
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.data.NovaPreferences
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.voice.LocalTtsFallback
import com.Lia.assistant.voice.VoiceForegroundService
import com.Lia.assistant.voice.VoiceServiceMode

enum class JoyaHubTab(val label: String) {
    PATTERN("Pattern"),
    STORIES("Stories"),
    TOOLS("Tools"),
    CONTROLS("Controls")
}

/**
 * 3D Luminous Joya Power Hub modal sheet:
 * 1) Pattern Lock setup / voice unlock / lock now / OS security shortcut
 * 2) Non-repeating Hindi Story Lounge (Sad, Love, Suspense, Comedy, Motivation)
 * 3) Auto-read all notifications, auto-answer calls, 3D lighting & background service stop
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JoyaPowerHubSheet(
    appState: NovaAppState,
    initialTab: JoyaHubTab = JoyaHubTab.STORIES,
    onDismiss: () -> Unit,
    onLightingChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val colors = LocalNovaColors.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var tab by remember { mutableStateOf(initialTab) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = NovaSpacing.lg)
                .padding(bottom = 28.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Joya 3D Power Hub",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
                color = colors.textPrimary
            )

            // Segmented tab row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                JoyaHubTab.entries.forEach { t ->
                    val active = tab == t
                    Surface(
                        color = if (active) colors.accent else colors.surfaceRaised,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, if (active) colors.accent else colors.surfaceBorder),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { tab = t }
                            .testTag("hub_tab_${t.name.lowercase()}")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = t.label,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (active) Color.White else colors.textPrimary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            when (tab) {
                JoyaHubTab.PATTERN -> PatternTabContent(onLocked = onDismiss)
                JoyaHubTab.STORIES -> StoriesTabContent()
                JoyaHubTab.TOOLS -> JoyaSmartToolsTab()
                JoyaHubTab.CONTROLS -> ControlsTabContent(
                    appState = appState,
                    onLightingChanged = onLightingChanged
                )
            }
        }
    }
}

@Composable
private fun PatternTabContent(onLocked: () -> Unit) {
    val context = LocalContext.current
    val colors = LocalNovaColors.current
    val hasPattern by JoyaPatternLockStore.hasPattern.collectAsStateWithLifecycle()
    val isEnabled by JoyaPatternLockStore.isEnabled.collectAsStateWithLifecycle()
    var padStatus by remember { mutableStateOf(PatternPadStatus.IDLE) }
    var feedback by remember {
        mutableStateOf(
            if (hasPattern) "नया पैटर्न बनाने के लिए कम से कम 4 डॉट जोड़ो"
            else "कम से कम 4 डॉट जोड़कर पैटर्न सेट करो बॉस"
        )
    }
    var voicePhrase by remember { mutableStateOf(JoyaPatternLockStore.getVoicePhrase(context)) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = feedback,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = when (padStatus) {
                PatternPadStatus.SUCCESS -> colors.success
                PatternPadStatus.ERROR -> colors.error
                else -> colors.textSecondary
            }
        )

        Joya3DPatternPad(
            status = padStatus,
            onPatternComplete = { nodes ->
                if (JoyaPatternLockStore.savePattern(context, nodes)) {
                    padStatus = PatternPadStatus.SUCCESS
                    feedback = "पैटर्न सेव हो गया और चालू है! अब बोलकर भी खोल सकते हो।"
                } else {
                    padStatus = PatternPadStatus.ERROR
                    feedback = "कम से कम 4 अलग-अलग डॉट जोड़ो बॉस।"
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
        )

        OutlinedTextField(
            value = voicePhrase,
            onValueChange = {
                voicePhrase = it
                JoyaPatternLockStore.saveVoicePhrase(context, it)
            },
            label = { Text("बोलकर खोलने वाला वाक्य (Voice Unlock)") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("pattern_voice_phrase_input")
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NovaButton(
                text = "अभी लॉक करो",
                icon = Icons.Default.Lock,
                style = NovaButtonStyle.PRIMARY,
                onClick = {
                    if (JoyaPatternLockStore.lockNow(context)) {
                        onLocked()
                    } else {
                        padStatus = PatternPadStatus.ERROR
                        feedback = "पहले ऊपर पैटर्न बनाओ बॉस।"
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("pattern_lock_now_btn")
            )
            NovaButton(
                text = "हटाओ",
                style = NovaButtonStyle.SECONDARY,
                onClick = {
                    JoyaPatternLockStore.clearPattern(context)
                    padStatus = PatternPadStatus.IDLE
                    feedback = "पैटर्न हटा दिया गया है।"
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("pattern_clear_btn")
            )
        }

        NovaSettingsRow(
            icon = Icons.Default.Security,
            title = "फ़ोन की सिस्टम लॉक स्क्रीन सेटिंग",
            subtitle = "Android की सुरक्षा से कोई ऐप सिस्टम PIN/पैटर्न नहीं खोल सकता — यहाँ से सीधे सेटिंग खोलो",
            value = if (isEnabled) "Joya On" else "Off",
            onClick = { JoyaPatternLockStore.openPhoneSecuritySettings(context) },
            modifier = Modifier.testTag("pattern_os_security_row")
        )
    }
}

@Composable
private fun StoriesTabContent() {
    val context = LocalContext.current
    val colors = LocalNovaColors.current
    var category by remember { mutableStateOf(JoyaStoryCategory.SAD) }
    var currentResult by remember {
        mutableStateOf(JoyaStoryLibrary.nextUniqueStory(context, JoyaStoryCategory.SAD))
    }

    val story = currentResult.first
    val (seen, total) = currentResult.second

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            JoyaStoryCategory.entries.forEach { cat ->
                val selected = category == cat
                Surface(
                    color = if (selected) colors.accent else colors.surfaceRaised,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .clickable {
                            category = cat
                            currentResult = JoyaStoryLibrary.nextUniqueStory(context, cat)
                        }
                        .testTag("story_cat_${cat.name.lowercase()}")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 14.dp)
                    ) {
                        Text(
                            text = cat.displayHindi,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = if (selected) Color.White else colors.textPrimary,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        NovaGlassCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.MenuBook,
                        contentDescription = null,
                        tint = colors.accent,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = story.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = "नई • $seen/$total",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.accent
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = story.bodyHindi,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "अंदाज़: ${story.styleHint}",
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            NovaButton(
                text = "जोया सुनाओ",
                icon = Icons.Default.VolumeUp,
                style = NovaButtonStyle.PRIMARY,
                onClick = { LocalTtsFallback.speak(context, "${story.title}। ${story.bodyHindi}", maxChars = 1_500) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("story_speak_btn")
            )
            NovaButton(
                text = "अगली नई",
                icon = Icons.Default.Refresh,
                style = NovaButtonStyle.SECONDARY,
                onClick = { currentResult = JoyaStoryLibrary.nextUniqueStory(context, category) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("story_next_btn")
            )
        }
    }
}

@Composable
private fun ControlsTabContent(
    appState: NovaAppState,
    onLightingChanged: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val colors = LocalNovaColors.current
    val serviceMode by VoiceForegroundService.mode.collectAsStateWithLifecycle()

    var autoReadAll by remember {
        mutableStateOf(
            NovaPreferences.getBoolean(context, NovaPreferences.Keys.AUTO_READ_ALL_NOTIFICATIONS, false)
        )
    }
    var autoAnswer by remember {
        mutableStateOf(
            NovaPreferences.getBoolean(context, NovaPreferences.Keys.AUTO_ANSWER_CALLS_ENABLED, false)
        )
    }
    var lighting3d by remember {
        mutableStateOf(
            NovaPreferences.getBoolean(context, NovaPreferences.Keys.LIGHTING_3D_ENABLED, true)
        )
    }

    val isServiceRunning = serviceMode != VoiceServiceMode.STOPPED

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        NovaSettingsRow(
            icon = Icons.Default.MarkChatRead,
            title = "मैसेज बिना पूछे पढ़कर सुनाओ",
            subtitle = "बंद रहने पर Joya अपने आप कोई मैसेज नहीं पढ़ेगी — सिर्फ़ आपके 'पढ़ो' कहने पर सुनाएगी",
            checked = autoReadAll,
            onCheckedChange = {
                autoReadAll = it
                NovaPreferences.putBoolean(context, NovaPreferences.Keys.AUTO_READ_ALL_NOTIFICATIONS, it)
            },
            modifier = Modifier.testTag("hub_auto_read_switch")
        )
        NovaSettingsRow(
            icon = Icons.Default.Call,
            title = "कॉल आने पर खुद उठाओ (Speaker)",
            subtitle = "Direct वर्ज़न में Phone permission चाहिए। Android कॉल के अंदर AI आवाज़ डालने नहीं देता।",
            checked = autoAnswer,
            onCheckedChange = {
                autoAnswer = it
                NovaPreferences.putBoolean(context, NovaPreferences.Keys.AUTO_ANSWER_CALLS_ENABLED, it)
            },
            modifier = Modifier.testTag("hub_auto_answer_switch")
        )
        NovaSettingsRow(
            icon = Icons.Default.AutoAwesome,
            title = "3D लाइटिंग और ग्लो",
            subtitle = "स्क्रीन के चारों तरफ़ 3D रंगीन ऑरोरा लाइटिंग",
            checked = lighting3d,
            onCheckedChange = {
                lighting3d = it
                NovaPreferences.putBoolean(context, NovaPreferences.Keys.LIGHTING_3D_ENABLED, it)
                Joya3DLightingController.setEnabled(it)
                onLightingChanged(it)
            },
            modifier = Modifier.testTag("hub_3d_lighting_switch")
        )

        NovaGlassCard {
            Text(
                text = if (isServiceRunning) "स्थिति: नोटिफ़िकेशन में चालू है (${serviceMode.name})" else "स्थिति: पूरी तरह बंद (Zero Background)",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = if (isServiceRunning) colors.success else colors.textSecondary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "अब \"हे जोया\" या \"है जो यार\" बोलने पर तुरंत सुनेगी। जब चाहो नीचे बटन से बैकग्राउंड पूरी तरह बंद कर दो।",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
            Spacer(Modifier.height(10.dp))
            NovaButton(
                text = if (isServiceRunning) "बैकग्राउंड अभी बंद करो" else "पूरी तरह बंद है",
                icon = Icons.Default.PowerSettingsNew,
                style = NovaButtonStyle.SECONDARY,
                onClick = {
                    appState.applyWakeWordEnabled(false)
                    VoiceForegroundService.stop(context)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("hub_stop_background_btn")
            )
        }
    }
}
