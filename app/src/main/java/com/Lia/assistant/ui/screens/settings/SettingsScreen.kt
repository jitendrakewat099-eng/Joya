package com.Lia.assistant.ui.screens.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TripOrigin
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Web
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.Lia.assistant.BuildConfig
import com.Lia.assistant.data.ApiKeyStore
import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.data.ThemeMode
import com.Lia.assistant.data.VoiceOption
import com.Lia.assistant.data.YouTubeApiKeyStore
import com.Lia.assistant.ui.components.NovaPickerDialog
import com.Lia.assistant.ui.components.NovaSettingsRow
import com.Lia.assistant.ui.components.NovaTextField
import com.Lia.assistant.ui.components.SoftRaisedCard
import com.Lia.assistant.ui.components.SoftScreenHeader
import com.Lia.assistant.ui.components.rememberAlwaysOnToggle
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
    onOpenAccessibilityDisclosure: () -> Unit,
    onBack: () -> Unit = {},
    onOpenBackup: () -> Unit = {},
    onOpenYaadein: () -> Unit = {},
    onOpenHistory: () -> Unit = {}
) {
    val context = LocalContext.current
    val colors = LocalNovaColors.current
    val bottomBarInset = LocalBottomBarInset.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var searchQuery by remember { mutableStateOf("") }
    var hasKey by remember { mutableStateOf(ApiKeyStore.hasKey(context)) }
    var keyRemaining by remember { mutableStateOf(ApiKeyStore.getRemainingLabel(context)) }
    var showKeyDialog by remember { mutableStateOf(false) }
    var keyDraft by remember { mutableStateOf("") }
    var hasYouTubeKey by remember { mutableStateOf(YouTubeApiKeyStore.hasKey(context)) }
    var showYouTubeKeyDialog by remember { mutableStateOf(false) }
    var youTubeKeyDraft by remember { mutableStateOf("") }
    var showLanguagePicker by remember { mutableStateOf(false) }
    var showThemePicker by remember { mutableStateOf(false) }
    var showVoicePicker by remember { mutableStateOf(false) }
    var showAdvancedControls by remember { mutableStateOf(false) }
    var showVoiceSliders by remember { mutableStateOf(false) }
    val onToggleAlwaysOn = rememberAlwaysOnToggle(appState)

    val q = searchQuery.trim().lowercase(Locale.ROOT)
    fun matches(vararg terms: String): Boolean {
        if (q.isEmpty()) return true
        return terms.any { it.lowercase(Locale.ROOT).contains(q) }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasKey = ApiKeyStore.hasKey(context)
                keyRemaining = ApiKeyStore.getRemainingLabel(context)
                hasYouTubeKey = YouTubeApiKeyStore.hasKey(context)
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
            .padding(bottom = bottomBarInset + 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SoftScreenHeader(
            title = "Settings",
            onBack = onBack,
            onBell = onOpenCommandCenter
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = NovaSpacing.md),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Soft recessed search bar ("Settings me dhundo")
            val searchShape = RoundedCornerShape(22.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .shadow(
                        elevation = if (colors.isDark) 2.dp else 4.dp,
                        shape = searchShape,
                        ambientColor = colors.depthShadow,
                        spotColor = colors.depthShadow
                    )
                    .clip(searchShape)
                    .background(if (colors.isDark) colors.surface else Color(0xFFDCE7F6).copy(alpha = 0.85f))
                    .border(
                        BorderStroke(1.dp, if (colors.isDark) colors.surfaceBorder else Color.White.copy(alpha = 0.82f)),
                        searchShape
                    )
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Search,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(10.dp))
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    cursorBrush = SolidColor(colors.accent),
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary),
                    decorationBox = { inner ->
                        Box(modifier = Modifier.fillMaxWidth()) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = "Settings me dhundo",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.textSecondary.copy(alpha = 0.88f)
                                )
                            }
                            inner()
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_search_input")
                )
            }

            // ACCOUNT
            if (matches("Personal", "name", "Gemini", "YouTube", "API", "key", "song", "music", "account")) {
                SettingsGroupHeader("ACCOUNT")
                SettingsGroupCard {
                    if (matches("Personal", "name", "profile", "account")) {
                        SoftSettingsRow(
                            icon = Icons.Filled.Person,
                            title = "Personal",
                            subtitle = if (appState.userName.isNotBlank()) "${appState.userName} · Naam aur profile"
                            else "Tumhara naam aur profile",
                            onClick = onOpenProfile,
                            testTag = "settings_personal_row"
                        )
                    }
                    if (matches("Gemini", "API", "key")) {
                        SettingsRowDivider()
                        SoftSettingsRow(
                            icon = Icons.Filled.Key,
                            title = "Gemini API Key",
                            subtitle = if (hasKey) "Key saved (${keyRemaining ?: "Active"}) · Chat, Research, Forge & Live"
                            else "Add your Gemini API key for Chat, Research, Forge & Live",
                            iconTint = colors.success,
                            onClick = {
                                keyDraft = ApiKeyStore.getKey(context)
                                showKeyDialog = true
                            },
                            testTag = "settings_api_key_row"
                        )
                    }
                    if (matches("YouTube", "API", "key", "song", "music")) {
                        SettingsRowDivider()
                        SoftSettingsRow(
                            icon = Icons.Filled.PlayArrow,
                            title = "YouTube Data API Key",
                            subtitle = if (hasYouTubeKey) "Encrypted & saved · Auto-plays first song in YouTube"
                            else "Add YouTube Data API v3 key to auto-play songs",
                            iconTint = if (hasYouTubeKey) colors.success else colors.accent,
                            onClick = {
                                youTubeKeyDraft = YouTubeApiKeyStore.getKey(context)
                                showYouTubeKeyDialog = true
                            },
                            testTag = "settings_youtube_api_key_row"
                        )
                    }
                }
            }

            // ASSISTANT
            if (matches(appState.assistantName, "persona", "bhasha", "language", "voice", "engine", "skills", "forge", "command", "history")) {
                SettingsGroupHeader("ASSISTANT")
                SettingsGroupCard {
                    SoftSettingsRow(
                        icon = Icons.Filled.Headphones,
                        title = appState.assistantName,
                        subtitle = "${appState.personality.displayName} · ${appState.language.displayName}",
                        onClick = onOpenPersonality,
                        testTag = "settings_persona_row"
                    )
                    SettingsRowDivider()
                    SoftSettingsRow(
                        icon = Icons.Filled.RecordVoiceOver,
                        title = "Voice engine",
                        subtitle = "${appState.voiceName} · ${String.format(Locale.US, "%.1fx", appState.speechSpeed)} speed",
                        onClick = { showVoiceSliders = !showVoiceSliders },
                        testTag = "settings_voice_engine_row"
                    )
                    AnimatedVisibility(visible = showVoiceSliders) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            SoftSettingsRow(
                                icon = Icons.Filled.Language,
                                title = "Language",
                                subtitle = appState.language.displayName,
                                onClick = { showLanguagePicker = true }
                            )
                            SoftSettingsRow(
                                icon = Icons.Filled.RecordVoiceOver,
                                title = "Voice",
                                subtitle = appState.voiceName,
                                onClick = { showVoicePicker = true }
                            )
                            NovaSettingsRow(
                                icon = Icons.Filled.Speed,
                                title = "Speech Speed",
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
                                    inactiveTrackColor = colors.textTertiary.copy(alpha = 0.25f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp)
                                    .testTag("speech_speed_slider")
                            )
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
                                    inactiveTrackColor = colors.textTertiary.copy(alpha = 0.25f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp)
                                    .testTag("voice_volume_slider")
                            )
                        }
                    }
                    SettingsRowDivider()
                    SoftSettingsRow(
                        icon = Icons.Filled.Bolt,
                        title = "Skills & Command Center",
                        subtitle = "Routines, deep research, telemetry aur tools",
                        onClick = onOpenCommandCenter,
                        testTag = "settings_skills_row"
                    )
                    SettingsRowDivider()
                    SoftSettingsRow(
                        icon = Icons.Filled.Web,
                        title = "Website Forge",
                        subtitle = "3D websites banao aur dekho",
                        onClick = onOpenForge,
                        testTag = "settings_forge_row"
                    )
                }
            }

            // KAAM AUR MESSAGES (24/7 Live, pickup, messages/calls)
            if (matches("24/7", "wake", "word", "joya", "hey", "वेक", "जोया", "always", "standby", "pickup", "slow", "network", "messages", "calls")) {
                AlwaysOnLiveSection(appState = appState)
            }

            // PRIVACY
            if (matches("privacy", "lock", "permissions", "accessibility", "app lock")) {
                SettingsGroupHeader("PRIVACY")
                SettingsGroupCard {
                    SoftSettingsRow(
                        icon = Icons.Filled.Lock,
                        title = "App Lock & Privacy",
                        subtitle = "${appState.assistantName} ko PIN aur safety settings se control karo",
                        onClick = onOpenPrivacy,
                        testTag = "settings_privacy_row"
                    )
                    SettingsRowDivider()
                    SoftSettingsRow(
                        icon = Icons.Filled.Security,
                        title = "Permissions",
                        subtitle = "Mic, contacts, calling, notifications",
                        onClick = onOpenPermissions,
                        testTag = "settings_permissions_row"
                    )
                    FlavorAccessibilitySettingsRows(onOpenDisclosure = onOpenAccessibilityDisclosure)
                }
            }

            // YAADEIN AUR DATA
            if (matches("backup", "restore", "yaadein", "data", "history", "export", "import")) {
                SettingsGroupHeader("YAADEIN AUR DATA")
                SettingsGroupCard {
                    SoftSettingsRow(
                        icon = Icons.Filled.CloudUpload,
                        title = "Backup",
                        subtitle = "Apni yaadein aur chats export aur restore karo",
                        onClick = onOpenBackup,
                        testTag = "settings_backup_row"
                    )
                    SettingsRowDivider()
                    SoftSettingsRow(
                        icon = Icons.Filled.Psychology,
                        title = "Yaadein",
                        subtitle = "Saved facts, rules aur sikhe hue tasks",
                        onClick = onOpenYaadein,
                        testTag = "settings_yaadein_row"
                    )
                    SettingsRowDivider()
                    SoftSettingsRow(
                        icon = Icons.Filled.History,
                        title = "Chat History",
                        subtitle = "${appState.conversations.size} saved conversations",
                        onClick = onOpenHistory,
                        testTag = "settings_history_row"
                    )
                }
            }

            // SYSTEM
            if (matches("system", "advanced", "theme", "orb", "motion", "battery", "debug", "about")) {
                SettingsGroupHeader("SYSTEM")
                SettingsGroupCard {
                    SoftSettingsRow(
                        icon = Icons.Filled.DarkMode,
                        title = "Theme",
                        subtitle = appState.themeMode.displayName,
                        onClick = { showThemePicker = true },
                        testTag = "settings_theme_row"
                    )
                    SettingsRowDivider()
                    SoftSettingsRow(
                        icon = Icons.Filled.TripOrigin,
                        title = "Orb Style",
                        subtitle = appState.orbStyle.displayName,
                        onClick = onOpenOrbStyle,
                        testTag = "settings_orb_row"
                    )
                    SettingsRowDivider()
                    SoftSettingsRow(
                        icon = Icons.Filled.Tune,
                        title = "Advanced Controls",
                        subtitle = "Calls, WhatsApp, automation, theme studio, Life Hub",
                        trailingIcon = if (showAdvancedControls || q.isNotEmpty()) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        onClick = { showAdvancedControls = !showAdvancedControls },
                        testTag = "settings_advanced_toggle"
                    )
                    SettingsRowDivider()
                    SoftSettingsRow(
                        icon = Icons.Filled.BugReport,
                        title = "Voice Pipeline Debugger",
                        subtitle = "Live latency, reconnect aur health logs",
                        onClick = onOpenDebug,
                        testTag = "settings_debug_row"
                    )
                    SettingsRowDivider()
                    SoftSettingsRow(
                        icon = Icons.Filled.BatteryChargingFull,
                        title = "Always-On Background",
                        subtitle = if (appState.alwaysOnEnabled) "Chalu · Live edge glow ke saath" else "Band · Battery save mode",
                        onClick = { onToggleAlwaysOn(!appState.alwaysOnEnabled) },
                        testTag = "settings_battery_row"
                    )
                    SettingsRowDivider()
                    SoftSettingsRow(
                        icon = Icons.Filled.Animation,
                        title = "Reduced Motion",
                        subtitle = if (appState.reducedMotion) "On · Animations frozen" else "Off · Smooth 3D & glow",
                        onClick = { appState.applyReducedMotion(!appState.reducedMotion) }
                    )
                    SettingsRowDivider()
                    SoftSettingsRow(
                        icon = Icons.Filled.Info,
                        title = "About ${appState.assistantName}",
                        subtitle = "App info & policies",
                        onClick = onOpenAbout,
                        testTag = "settings_about_row"
                    )
                }
            }

            // All existing specialized sections stay fully functional inside Advanced Controls (or auto-shown on search)
            AnimatedVisibility(visible = showAdvancedControls || q.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SettingsGroupHeader("ALL CONTROLS")
                    SoftRaisedCard {
                        NovaSettingsRow(
                            icon = Icons.Filled.Security,
                            title = "Phone Pickup Greeting",
                            subtitle = "Say 'Ji, bataiye?' calmly on pickup",
                            checked = appState.phoneTouchGreeting,
                            onCheckedChange = { enabled ->
                                appState.applyPhoneTouchGreeting(enabled)
                                VoiceSessionManager.refreshPickupGreetingSetting(context)
                            }
                        )
                        NovaSettingsRow(
                            icon = Icons.Filled.Mic,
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
                }
            }

            Spacer(Modifier.height(4.dp))
            Text(
                text = "${appState.assistantName} v${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = colors.textTertiary,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
        }
    }

    if (showKeyDialog) {
        AlertDialog(
            onDismissRequest = { showKeyDialog = false },
            containerColor = colors.surfaceRaised,
            title = { Text("Gemini API Key", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(NovaSpacing.sm)) {
                    Text(
                        text = "Enter your personal Gemini API key below. It is stored locally on your device and used directly for Chat, Deep Research, Website Forge, and Gemini Live voice (clears automatically after 3 days).",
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
                        }) { Text("Clear", color = colors.error) }
                    }
                    TextButton(onClick = { showKeyDialog = false }) {
                        Text("Cancel", color = colors.textSecondary)
                    }
                }
            }
        )
    }

    if (showYouTubeKeyDialog) {
        AlertDialog(
            onDismissRequest = { showYouTubeKeyDialog = false },
            containerColor = colors.surfaceRaised,
            title = { Text("YouTube Data API Key", color = colors.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(NovaSpacing.sm)) {
                    Text(
                        text = "Enter your YouTube Data API v3 key. It is encrypted with Android Keystore on this device and used when you ask to play a song so the first matching video opens directly in YouTube.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    NovaTextField(
                        value = youTubeKeyDraft,
                        onValueChange = { youTubeKeyDraft = it },
                        placeholder = "AIza...",
                        isPassword = true
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        YouTubeApiKeyStore.saveKey(context, youTubeKeyDraft)
                        hasYouTubeKey = YouTubeApiKeyStore.hasKey(context)
                        showYouTubeKeyDialog = false
                    },
                    modifier = Modifier.testTag("youtube_api_key_save_button")
                ) { Text("Save", color = colors.accent) }
            },
            dismissButton = {
                Row {
                    if (hasYouTubeKey) {
                        TextButton(
                            onClick = {
                                YouTubeApiKeyStore.clearKey(context)
                                hasYouTubeKey = false
                                youTubeKeyDraft = ""
                                showYouTubeKeyDialog = false
                            },
                            modifier = Modifier.testTag("youtube_api_key_clear_button")
                        ) { Text("Clear", color = colors.error) }
                    }
                    TextButton(onClick = { showYouTubeKeyDialog = false }) {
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

@Composable
private fun SettingsGroupHeader(title: String) {
    val colors = LocalNovaColors.current
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.ExtraBold,
            fontSize = 11.sp,
            letterSpacing = 1.1.sp
        ),
        color = colors.textSecondary,
        modifier = Modifier.padding(start = 6.dp, top = 4.dp)
    )
}

@Composable
private fun SettingsGroupCard(content: @Composable ColumnScope.() -> Unit) {
    SoftRaisedCard(
        shape = RoundedCornerShape(24.dp),
        elevation = 8.dp,
        padding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
        content = content
    )
}

@Composable
private fun SettingsRowDivider() {
    val colors = LocalNovaColors.current
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 14.dp),
        thickness = 0.8.dp,
        color = if (colors.isDark) colors.surfaceBorder else Color(0xFFE1EBF7)
    )
}

@Composable
private fun SoftSettingsRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    iconTint: Color? = null,
    trailingIcon: ImageVector = Icons.Filled.ChevronRight,
    testTag: String? = null,
    onClick: () -> Unit
) {
    val colors = LocalNovaColors.current
    val resolvedTint = iconTint ?: colors.accent
    Row(
        modifier = Modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .fillMaxWidth()
            .defaultMinSize(minHeight = 60.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .shadow(
                    elevation = if (colors.isDark) 0.dp else 4.dp,
                    shape = RoundedCornerShape(13.dp),
                    ambientColor = colors.depthShadow
                )
                .clip(RoundedCornerShape(13.dp))
                .background(if (colors.isDark) colors.surfaceRaised else Color.White),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = resolvedTint,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                ),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                    color = colors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Icon(
            imageVector = trailingIcon,
            contentDescription = null,
            tint = colors.textTertiary,
            modifier = Modifier.size(18.dp)
        )
    }
}
