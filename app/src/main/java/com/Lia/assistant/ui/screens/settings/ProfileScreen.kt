package com.Lia.assistant.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.license.AccessKeySection
import com.Lia.assistant.ui.components.GlowingOwnerAvatar
import com.Lia.assistant.ui.components.NovaButton
import com.Lia.assistant.ui.components.NovaButtonStyle
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaSectionHeader
import com.Lia.assistant.ui.components.NovaSettingsRow
import com.Lia.assistant.ui.components.NovaTextField
import com.Lia.assistant.ui.components.NovaTopBar
import com.Lia.assistant.ui.components.rememberAlwaysOnToggle
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaRadii
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.ui.theme.nightSky
import com.Lia.assistant.voice.AppLockPolicyController
import com.Lia.assistant.voice.ZoyaGlowController
import com.Lia.assistant.voice.ZoyaGlowPalette

@Composable
fun ProfileScreen(
    appState: NovaAppState,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalNovaColors.current
    val activeGlow by ZoyaGlowController.activeGlow.collectAsStateWithLifecycle()
    val onToggleAlwaysOn = rememberAlwaysOnToggle(appState)

    var userDraft by remember(appState.userName) { mutableStateOf(appState.userName) }
    var assistantDraft by remember(appState.assistantName) { mutableStateOf(appState.assistantName) }
    var savedBanner by remember { mutableStateOf(false) }

    val ownerDisplayName = appState.userName.ifBlank { "Jitendra" }
    val lockedCount = remember(context) { AppLockPolicyController.lockedCount(context) }
    val isOwnerUnlocked = remember(context) { AppLockPolicyController.isOwnerSessionUnlocked(context) }
    val glowChipColor = if (activeGlow.id != ZoyaGlowPalette.IDLE.id) {
        Color(activeGlow.colorArgb)
    } else {
        colors.accent
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nightSky(colors.accent)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = NovaSpacing.lg)
            .padding(bottom = NovaSpacing.xl),
        verticalArrangement = Arrangement.spacedBy(NovaSpacing.md)
    ) {
        NovaTopBar(title = "Profile", onBack = onBack)

        // Glowing owner portrait hero
        NovaGlassCard(elevation = 8.dp) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                GlowingOwnerAvatar(
                    size = 116.dp,
                    ownerName = ownerDisplayName,
                    ringWidth = 3.5.dp,
                    modifier = Modifier.testTag("owner_glowing_avatar")
                )
                Spacer(Modifier.height(NovaSpacing.sm))
                Text(
                    text = ownerDisplayName,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary
                )
                Spacer(Modifier.height(NovaSpacing.xs))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(NovaRadii.pill))
                        .background(glowChipColor.copy(alpha = 0.14f))
                        .border(
                            BorderStroke(1.dp, glowChipColor.copy(alpha = 0.45f)),
                            RoundedCornerShape(NovaRadii.pill)
                        )
                        .padding(horizontal = NovaSpacing.md, vertical = 6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.VerifiedUser,
                        contentDescription = null,
                        tint = glowChipColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(NovaSpacing.xs))
                    Text(
                        text = if (activeGlow.id != ZoyaGlowPalette.IDLE.id) {
                            "Aura: ${activeGlow.name}"
                        } else {
                            "Owner · Live Glow Ring"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.textPrimary
                    )
                }
            }
        }

        NovaSectionHeader("Voice & Presence")
        NovaGlassCard(elevation = 5.dp) {
            NovaSettingsRow(
                icon = Icons.Default.Mic,
                title = "Always-On ${appState.assistantName}",
                subtitle = "Keep listening in background with live edge glow (uses battery & foreground mic)",
                checked = appState.alwaysOnEnabled,
                onCheckedChange = onToggleAlwaysOn
            )
        }

        NovaSectionHeader("Owner Lock Status")
        NovaGlassCard(elevation = 5.dp) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(NovaSpacing.sm)
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Owner lock status",
                    tint = if (isOwnerUnlocked) colors.success else colors.accent,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(22.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(NovaSpacing.xs)) {
                    Text(
                        text = if (isOwnerUnlocked) {
                            "In-app owner session unlocked"
                        } else {
                            "App-lock guard ready · $lockedCount apps protected"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "Joya can lock your phone screen (Direct edition) and guard protected apps using your passphrase (\"मैं जितेंद्र हूँ\").",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                    Text(
                        text = "Android security note: third-party apps cannot unlock the OS lock screen using a custom voiceprint or a static photo. Please use your device's built-in Face Unlock, Fingerprint, or PIN to unlock Android.",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textTertiary
                    )
                }
            }
        }

        NovaSectionHeader("Names & Identity")
        NovaGlassCard {
            Text("Your name", style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
            Spacer(Modifier.height(NovaSpacing.xs))
            NovaTextField(
                value = userDraft,
                onValueChange = {
                    userDraft = it
                    savedBanner = false
                },
                placeholder = "How should ${appState.assistantName} greet you?"
            )

            Spacer(Modifier.height(NovaSpacing.lg))

            Text("Assistant name", style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
            Spacer(Modifier.height(NovaSpacing.xs))
            NovaTextField(
                value = assistantDraft,
                onValueChange = {
                    assistantDraft = it
                    savedBanner = false
                },
                placeholder = "Joya"
            )

            Spacer(Modifier.height(NovaSpacing.lg))
            NovaButton(
                text = if (savedBanner) "Saved" else "Save Changes",
                onClick = {
                    appState.applyUserName(userDraft)
                    appState.applyAssistantName(assistantDraft)
                    savedBanner = true
                },
                style = NovaButtonStyle.PRIMARY,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("profile_save_button")
            )
        }

        // Flavor-specific access key licensing section (empty in Play flavor)
        AccessKeySection()
    }
}
