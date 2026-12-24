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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Lia.assistant.BuildConfig
import com.Lia.assistant.data.AssistantBrand
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.components.NovaSectionHeader
import com.Lia.assistant.ui.components.NovaTopBar
import com.Lia.assistant.ui.fx.LiaOrb3D
import com.Lia.assistant.ui.theme.InstrumentSerifFamily
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.ui.theme.nightSky
import com.Lia.assistant.voice.VoiceSessionManager
import java.util.Locale

@Composable
fun PrivacyScreen(assistantName: String, onBack: () -> Unit) {
    val colors = LocalNovaColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .nightSky(colors.lagoon)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = NovaSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(NovaSpacing.md)
    ) {
        NovaTopBar(title = "Privacy", onBack = onBack)
        NovaGlassCard {
            Text(
                text = "Your data stays on your device",
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary
            )
            Spacer(Modifier.height(NovaSpacing.sm))
            Text(
                text = "• Your Gemini API key is saved only in private device preferences and is never logged.\n" +
                    "• Audio, prompts, transcripts, and generated HTML are never written to logs.\n" +
                    "• $assistantName connects directly to Google's Gemini API using your key.\n" +
                    "• Saved memories, routines, and chat history stay strictly in local device storage.\n" +
                    "• Generated websites are rendered inside a sandboxed WebView without bridge access.",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
        }
    }
}

@Composable
fun AboutScreen(appState: NovaAppState, onBack: () -> Unit) {
    val colors = LocalNovaColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .nightSky(colors.accent)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = NovaSpacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(NovaSpacing.md)
    ) {
        NovaTopBar(title = "About", onBack = onBack)
        Spacer(Modifier.height(NovaSpacing.md))
        LiaOrb3D(
            state = NovaOrbState.IDLE,
            size = 120.dp,
            style = appState.orbStyle,
            assistantName = appState.assistantName
        )
        Text(
            text = appState.assistantName,
            fontFamily = InstrumentSerifFamily,
            style = MaterialTheme.typography.displayMedium,
            color = colors.textPrimary
        )
        Text(
            text = AssistantBrand.TAGLINE,
            fontFamily = InstrumentSerifFamily,
            fontStyle = FontStyle.Italic,
            style = MaterialTheme.typography.headlineMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.Center
        )
        NovaGlassCard(modifier = Modifier.fillMaxWidth()) {
            DebugMetricRow("Version", BuildConfig.VERSION_NAME)
            DebugMetricRow(
                "Edition",
                if (BuildConfig.IS_DIRECT_FLAVOR) "Direct (full screen actions)" else "Google Play (compliant)"
            )
            DebugMetricRow("Fonts", "Instrument Serif & Manrope (SIL OFL 1.1)")
            DebugMetricRow("Design", "A pearl of light in the night")
        }
    }
}

@Composable
fun DebugScreen(onBack: () -> Unit) {
    val colors = LocalNovaColors.current
    val state by VoiceSessionManager.state.collectAsStateWithLifecycle()
    val isActive by VoiceSessionManager.isActive.collectAsStateWithLifecycle()
    val personality by VoiceSessionManager.currentPersonality.collectAsStateWithLifecycle()
    val configLang by VoiceSessionManager.currentLanguage.collectAsStateWithLifecycle()
    val detectedLang by VoiceSessionManager.detectedLanguage.collectAsStateWithLifecycle()
    val vad by VoiceSessionManager.vadActive.collectAsStateWithLifecycle()
    val muted by VoiceSessionManager.muted.collectAsStateWithLifecycle()
    val amplitude by VoiceSessionManager.amplitude.collectAsStateWithLifecycle()
    val turn by VoiceSessionManager.latencyTracker.currentTurn.collectAsStateWithLifecycle()
    val reconnects by VoiceSessionManager.latencyTracker.reconnectCount.collectAsStateWithLifecycle()
    val lastError by VoiceSessionManager.lastError.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nightSky(colors.edgeViolet)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = NovaSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(NovaSpacing.md)
    ) {
        NovaTopBar(title = "Voice Pipeline Debugger", onBack = onBack)

        NovaSectionHeader("Live Session")
        NovaGlassCard {
            DebugMetricRow("Connection State", state.name)
            DebugMetricRow("Session Active", if (isActive) "Yes" else "No")
            DebugMetricRow("Personality", personality.displayName)
            DebugMetricRow("Configured Language", configLang.displayName)
            DebugMetricRow("Detected Language", detectedLang.name)
            DebugMetricRow("VAD Active", if (vad) "Speaking" else "Silent")
            DebugMetricRow("Mic State", if (muted) "Muted" else "Open")
            DebugMetricRow("Amplitude", String.format(Locale.US, "%.3f", amplitude))
            DebugMetricRow("Reconnects", reconnects.toString())
            if (!lastError.isNullOrBlank()) {
                Spacer(Modifier.height(NovaSpacing.xs))
                Text(lastError.orEmpty(), style = MaterialTheme.typography.bodySmall, color = colors.error)
            }
        }

        NovaSectionHeader("Per-Turn Latency")
        NovaGlassCard {
            DebugMetricRow("First Audio Delta", turn.firstAudioDeltaMs?.let { "$it ms" } ?: "—")
            DebugMetricRow("Total Turn Delta", turn.totalTurnDeltaMs?.let { "$it ms" } ?: "—")
            DebugMetricRow("Tool Execution Delta", turn.toolDeltaMs?.let { "$it ms" } ?: "—")
        }
    }
}

@Composable
private fun DebugMetricRow(label: String, value: String) {
    val colors = LocalNovaColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
        Text(value, style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
    }
}
