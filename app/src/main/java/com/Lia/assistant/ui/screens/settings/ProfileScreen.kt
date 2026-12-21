package com.Lia.assistant.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.license.AccessKeySection
import com.Lia.assistant.ui.components.NovaButton
import com.Lia.assistant.ui.components.NovaButtonStyle
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaTextField
import com.Lia.assistant.ui.components.NovaTopBar
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.ui.theme.nightSky

@Composable
fun ProfileScreen(
    appState: NovaAppState,
    onBack: () -> Unit
) {
    val colors = LocalNovaColors.current
    var userDraft by remember(appState.userName) { mutableStateOf(appState.userName) }
    var assistantDraft by remember(appState.assistantName) { mutableStateOf(appState.assistantName) }
    var savedBanner by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nightSky(colors.accent)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = NovaSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(NovaSpacing.md)
    ) {
        NovaTopBar(title = "Profile", onBack = onBack)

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
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Flavor-specific access key licensing section (empty in Play flavor)
        AccessKeySection()
    }
}
