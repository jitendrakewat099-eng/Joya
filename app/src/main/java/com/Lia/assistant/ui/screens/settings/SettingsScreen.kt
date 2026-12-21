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
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.TripOrigin
import androidx.compose.material.icons.filled.Web
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.unit.dp
import com.Lia.assistant.data.ApiKeyStore
import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.data.ThemeMode
import com.Lia.assistant.data.VoiceOption
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaPickerDialog
import com.Lia.assistant.ui.components.NovaSectionHeader
import com.Lia.assistant.ui.components.NovaSettingsRow
import com.Lia.assistant.ui.components.NovaTextField
import com.Lia.assistant.ui.components.NovaTopBar
import com.Lia.assistant.ui.fx.LiaOrb3D
import com.Lia.assistant.ui.navigation.FlavorAccessibilitySettingsRows
import com.Lia.assistant.ui.theme.LocalBottomBarInset
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.ui.theme.nightSky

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
    onOpenAccessibilityDisclosure: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalNovaColors.current
    val bottomBarInset = LocalBottomBarInset.current

    var hasKey by remember { mutableStateOf(ApiKeyStore.hasKey(context)) }
    var showKeyDialog by remember { mutableStateOf(false) }
    var keyDraft by remember { mutableStateOf("") }
    var showLanguagePicker by remember { mutableStateOf(false) }
    var showThemePicker by remember { mutableStateOf(false) }
    var showVoicePicker by remember { mutableStateOf(false) }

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
            }
        }

        NovaSectionHeader("Gemini Connection")
        NovaGlassCard(elevation = 6.dp) {
            NovaSettingsRow(
                icon = Icons.Default.Key,
                title = "Gemini API Key",
                subtitle = "Stored locally on this device only",
                value = if (hasKey) "Saved" else "Required",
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
                icon = Icons.Default.RecordVoiceOver,
                title = "Voice",
                value = appState.voiceName,
                onClick = { showVoicePicker = true }
            )
            NovaSettingsRow(
                icon = Icons.Default.Web,
                title = "Website Forge",
                subtitle = "Create & view generated 3D websites",
                onClick = onOpenForge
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
                        text = "Paste your personal Gemini API key. It stays in private device storage and is never logged.",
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
                    showKeyDialog = false
                }) { Text("Save", color = colors.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showKeyDialog = false }) {
                    Text("Cancel", color = colors.textSecondary)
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
