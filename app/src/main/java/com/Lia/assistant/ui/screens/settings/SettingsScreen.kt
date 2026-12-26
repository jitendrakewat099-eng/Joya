package com.Lia.assistant.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TripOrigin
import androidx.compose.material.icons.filled.Web
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.Lia.assistant.data.ApiKeyStore
import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.data.ThemeMode
import com.Lia.assistant.data.VoiceOption
import com.Lia.assistant.ui.components.GlowingOwnerAvatar
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaPickerDialog
import com.Lia.assistant.ui.components.NovaSectionHeader
import com.Lia.assistant.ui.components.NovaSettingsRow
import com.Lia.assistant.ui.components.NovaTextField
import com.Lia.assistant.ui.components.NovaTopBar
import com.Lia.assistant.ui.components.rememberAlwaysOnToggle
import com.Lia.assistant.ui.fx.LiaOrb3D
import com.Lia.assistant.ui.navigation.FlavorAccessibilitySettingsRows
import com.Lia.assistant.ui.theme.LocalBottomBarInset
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.ui.theme.nightSky
import com.Lia.assistant.voice.VoiceSessionManager
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    appState: NovaAppState,
    onOpenProfile: () -> Unit,
    onOpenPersonality: () -> Unit,
    onOpenOrbStyle: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenDebug: () -> Unit,
    onOpenForge: () -> Unit,
    onOpenCommandCenter: () -> Unit,
    onOpenAccessibilityDisclosure: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalNovaColors.current
    val bottomBarInset = LocalBottomBarInset.current

    val lifecycleOwner = LocalLifecycleOwner.current
    var hasKey by remember { mutableStateOf(ApiKeyStore.hasKey(context)) }
    var keyRemaining by remember { mutableStateOf(ApiKeyStore.getRemainingLabel(context)) }
    var showKeyDialog by remember { mutableStateOf(false) }
    var keyDraft by remember { mutableStateOf("") }
    var showLanguagePicker by remember { mutableStateOf(false) }
    var showThemePicker by remember { mutableStateOf(false) }
    var showVoicePicker by remember { mutableStateOf(false) }
    val onToggleAlwaysOn = rememberAlwaysOnToggle(appState)

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasKey = ApiKeyStore.hasKey(context)
                keyRemaining = ApiKeyStore.getRemainingLabel(context)
                appState.refreshAppThemeFromPrefs()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nightSky(colors.accent)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = NovaSpacing.lg)
            .padding(bottom = bottomBarInset + NovaSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(NovaSpacing.md)
    ) {
        NovaTopBar(title = "Settings")

        // Profile summary card
        NovaGlassCard(elevation = 8.dp, onClick = onOpenProfile) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LiaOrb3D(
                    state = NovaOrbState.IDLE,
                    size = 54.dp,
                    style = appState.orbStyle,
                    assistantName = appState.assistantName
                )
                Spacer(Modifier.width(NovaSpacing.md))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = appState.assistantName,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary
                    )
                    Text(
                        text = if (appState.userName.isNotBlank()) "Companion for ${appState.userName}"
                        else "Tap to rename or personalize",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                Spacer(Modifier.width(NovaSpacing.sm))
                GlowingOwnerAvatar(
                    size = 40.dp,
                    ownerName = appState.userName.ifBlank { "Jitendra" },
                    ringWidth = 2.dp
                )
            }
        }

        NovaSectionHeader("Gemini Connection")
        NovaGlassCard(elevation = 6.dp) {
            NovaSettingsRow(
                icon = Icons.Default.Key,
                title = "Gemini API Key",
                subtitle = if (hasKey) "Stored locally · auto-clears after 3 days" else "Stored locally on this device for 3 days",
                value = if (hasKey) keyRemaining ?: "Saved" else "Required",
                iconTint = if (hasKey) colors.success else colors.warning,
                onClick = {
                    keyDraft = ApiKeyStore.getKey(context)
                    showKeyDialog = true
                }
            )
        }

        NovaSectionHeader("Assistant Brain")
        NovaGlassCard(elevation = 5.dp) {
            NovaSettingsRow(
                icon = Icons.Default.Psychology,
                title = "Personality",
                value = appState.personality.displayName,
                onClick = onOpenPersonality
            )
            NovaSettingsRow(
                icon = Icons.Default.Language,
                title = "Language",
                value = appState.language.displayName,
                onClick = { showLanguagePicker = true }
            )
            NovaSettingsRow(
                icon = Icons.Default.Web,
                title = "Website Forge",
                subtitle = "Create & view generated 3D websites",
                onClick = onOpenForge
            )
            NovaSettingsRow(
                icon = Icons.Default.Dashboard,
                title = "Command Center",
                subtitle = "Telemetry HUD, Deep Research, Memory & Routines",
                onClick = onOpenCommandCenter
            )
            NovaSettingsRow(
                icon = Icons.Default.Security,
                title = "Phone Pickup Greeting",
                subtitle = "Say 'Ji, bataiye?' calmly on pickup (never asks 'Aap kaun?')",
                checked = appState.phoneTouchGreeting,
                onCheckedChange = { enabled ->
                    appState.applyPhoneTouchGreeting(enabled)
                    VoiceSessionManager.refreshPickupGreetingSetting(context)
                }
            )
            NovaSettingsRow(
                icon = Icons.Default.Mic,
                title = "Always-On ${appState.assistantName}",
                subtitle = "Keep listening in background with live edge glow",
                checked = appState.alwaysOnEnabled,
                onCheckedChange = onToggleAlwaysOn
            )
        }

        DailyAutomationSection(appState = appState)

        ReliabilityAndCustomSection(appState = appState)

        EverydayAndTrustSection(appState = appState)

        ConnectionAndRulesSection()

        MessageAssistantSection(appState = appState)

        OuterScreenLookSection()

        AppThemeStudioSection(appState = appState)

        AppManagerSection()

        CallFeaturesSection()

        UniversalAppControlSection()

        NetworkAndTouchSection()

        LifeHubSection()

        NovaSectionHeader("Voice & Speed")
        NovaGlassCard(elevation = 5.dp) {
            NovaSettingsRow(
                icon = Icons.Default.RecordVoiceOver,
                title = "Voice",
                subtitle = VoiceOption.ALL.firstOrNull {
                    it.geminiVoiceName.equals(appState.voiceName, ignoreCase = true)
                }?.description,
                value = appState.voiceName,
                onClick = { showVoicePicker = true }
            )
            Spacer(Modifier.height(NovaSpacing.xs))
            NovaSettingsRow(
                icon = Icons.Default.Speed,
                title = "Speech Speed",
                subtitle = "Slightly faster keeps replies lively and clear",
                value = String.format(Locale.US, "%.1fx", appState.speechSpeed)
            )
            Slider(
                value = appState.speechSpeed,
                onValueChange = { appState.applySpeechSpeed(it) },
                valueRange = 0.6f..1.6f,
                steps = 9,
                colors = SliderDefaults.colors(
                    thumbColor = colors.accent,
                    activeTrackColor = colors.accent,
                    inactiveTrackColor = colors.surfaceBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = NovaSpacing.sm)
                    .testTag("speech_speed_slider")
            )
            Spacer(Modifier.height(NovaSpacing.xs))
            NovaSettingsRow(
                icon = Icons.AutoMirrored.Filled.VolumeUp,
                title = "Voice Volume",
                value = "${(appState.voiceVolume * 100f).roundToInt()}%"
            )
            Slider(
                value = appState.voiceVolume,
                onValueChange = {
                    appState.applyVoiceVolume(it)
                    VoiceSessionManager.setVolume(it)
                },
                valueRange = 0.1f..1.0f,
                colors = SliderDefaults.colors(
                    thumbColor = colors.accent,
                    activeTrackColor = colors.accent,
                    inactiveTrackColor = colors.surfaceBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = NovaSpacing.sm)
                    .testTag("voice_volume_slider")
            )
        }

        NovaSectionHeader("Appearance & Motion")
        NovaGlassCard(elevation = 4.dp) {
            NovaSettingsRow(
                icon = Icons.Default.TripOrigin,
                title = "Orb Style",
                value = appState.orbStyle.displayName,
                onClick = onOpenOrbStyle
            )
            NovaSettingsRow(
                icon = Icons.Default.DarkMode,
                title = "Theme",
                value = appState.themeMode.displayName,
                onClick = { showThemePicker = true }
            )
            NovaSettingsRow(
                icon = Icons.Default.Animation,
                title = "Reduced Motion",
                subtitle = "Freeze orb shaders and parallax",
                checked = appState.reducedMotion,
                onCheckedChange = { appState.applyReducedMotion(it) }
            )
        }

        NovaSectionHeader("Privacy, Access & Info")
        NovaGlassCard(elevation = 3.dp) {
            NovaSettingsRow(
                icon = Icons.Default.Security,
                title = "Permissions",
                subtitle = "Mic, contacts, calling, notifications",
                onClick = onOpenPermissions
            )
            // Direct flavor adds Accessibility disclosure row; Play flavor is empty no-op
            FlavorAccessibilitySettingsRows(onOpenDisclosure = onOpenAccessibilityDisclosure)
            NovaSettingsRow(
                icon = Icons.Default.Lock,
                title = "Privacy",
                onClick = onOpenPrivacy
            )
            NovaSettingsRow(
                icon = Icons.Default.Person,
                title = "Profile",
                onClick = onOpenProfile
            )
            NovaSettingsRow(
                icon = Icons.Default.BugReport,
                title = "Voice Pipeline Debugger",
                onClick = onOpenDebug
            )
            NovaSettingsRow(
                icon = Icons.Default.Info,
                title = "About ${appState.assistantName}",
                onClick = onOpenAbout
            )
        }
        Spacer(Modifier.height(NovaSpacing.md))
    }

    if (showKeyDialog) {
        AlertDialog(
            onDismissRequest = { showKeyDialog = false },
            containerColor = colors.surfaceRaised,
            title = { Text("Gemini API Key", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(NovaSpacing.sm)) {
                    Text(
                        text = "Paste your personal Gemini API key. It stays in private device storage for 3 days (72 hours) and then clears automatically. Google controls your actual API quota and billing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    NovaTextField(
                        value = keyDraft,
                        onValueChange = { keyDraft = it },
                        placeholder = "AIza...",
                        isPassword = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    ApiKeyStore.saveKey(context, keyDraft)
                    hasKey = ApiKeyStore.hasKey(context)
                    keyRemaining = ApiKeyStore.getRemainingLabel(context)
                    showKeyDialog = false
                }) { Text("Save (3 days)", color = colors.accent) }
            },
            dismissButton = {
                Row {
                    if (hasKey) {
                        TextButton(onClick = {
                            ApiKeyStore.clearKey(context)
                            hasKey = false
                            keyRemaining = null
                            keyDraft = ""
                            showKeyDialog = false
                        }) {
                            Text("Clear", color = colors.error)
                        }
                    }
                    TextButton(onClick = { showKeyDialog = false }) {
                        Text("Cancel", color = colors.textSecondary)
                    }
                }
            }
        )
    }

    if (showLanguagePicker) {
        NovaPickerDialog(
            title = "Language",
            options = LanguagePreference.entries,
            selected = appState.language,
            labelOf = { it.displayName },
            descriptionOf = { it.description },
            onSelect = { appState.applyLanguage(it) },
            onDismiss = { showLanguagePicker = false }
        )
    }

    if (showThemePicker) {
        NovaPickerDialog(
            title = "Theme",
            options = ThemeMode.entries,
            selected = appState.themeMode,
            labelOf = { it.displayName },
            onSelect = { appState.applyThemeMode(it) },
            onDismiss = { showThemePicker = false }
        )
    }

    if (showVoicePicker) {
        NovaPickerDialog(
            title = "Voice",
            options = VoiceOption.ALL,
            selected = VoiceOption.ALL.firstOrNull {
                it.geminiVoiceName.equals(appState.voiceName, ignoreCase = true)
            } ?: VoiceOption.ALL.first(),
            labelOf = { it.displayName },
            descriptionOf = { it.description },
            onSelect = { appState.applyVoiceName(it.geminiVoiceName) },
            onDismiss = { showVoicePicker = false }
        )
    }
}
