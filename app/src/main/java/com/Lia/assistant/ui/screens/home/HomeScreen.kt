package com.Lia.assistant.ui.screens.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ChatBubbleOutline
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Web
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.license.AccessKeyBanner
import com.Lia.assistant.ui.components.NovaButton
import com.Lia.assistant.ui.components.NovaButtonStyle
import com.Lia.assistant.ui.components.NovaGlassCard
import com.Lia.assistant.ui.fx.LiaOrb3D
import com.Lia.assistant.ui.theme.InstrumentSerifFamily
import com.Lia.assistant.ui.theme.LocalBottomBarInset
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.ui.theme.nightSky
import com.Lia.assistant.ui.theme.rememberDeviceTilt
import com.Lia.assistant.voice.VoiceSessionManager
import java.util.Calendar

private data class TrySayingPrompt(val label: String, val phrase: String, val action: String)

@Composable
fun HomeScreen(
    appState: NovaAppState,
    onOpenVoice: () -> Unit,
    onOpenChat: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenQuickActions: () -> Unit,
    onOpenForge: () -> Unit
) {
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current
    val bottomBarInset = LocalBottomBarInset.current
    val tilt by rememberDeviceTilt(enabled = !reducedMotion)

    val orbState by VoiceSessionManager.state.collectAsStateWithLifecycle()
    val amplitude by VoiceSessionManager.amplitude.collectAsStateWithLifecycle()

    val ambientTarget = when (orbState) {
        NovaOrbState.LISTENING -> colors.lagoon
        NovaOrbState.SPEAKING -> colors.lotus
        NovaOrbState.ERROR -> colors.error
        else -> colors.accent
    }
    val ambientColor by animateColorAsState(ambientTarget, tween(450), label = "homeAmbient")

    val greeting = remember(appState.userName) {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val base = when {
            hour < 12 -> "Good morning"
            hour < 17 -> "Good afternoon"
            else -> "Good evening"
        }
        if (appState.userName.isNotBlank()) "$base, ${appState.userName}" else base
    }

    val tryCards = remember {
        listOf(
            TrySayingPrompt("Website Forge", "Ek cafe ki website banao", "FORGE"),
            TrySayingPrompt("Open App", "YouTube kholo", "VOICE"),
            TrySayingPrompt("Quick Call", "Mummy ko call karo", "VOICE"),
            TrySayingPrompt("Daily Chat", "Aaj ka din kaisa rahega?", "CHAT"),
            TrySayingPrompt("Quick Actions", "Explore all phone tools", "QUICK")
        )
    }
    val rowState = rememberLazyListState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nightSky(ambientColor, tilt.x, tilt.y)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(bottom = bottomBarInset + NovaSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header with floating glass logo and profile circles
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = NovaSpacing.lg, vertical = NovaSpacing.md),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceGlass)
                        .border(BorderStroke(1.dp, colors.surfaceBorder), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.AutoAwesome,
                        contentDescription = appState.assistantName,
                        tint = colors.accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(NovaSpacing.sm))
                Text(
                    text = appState.assistantName,
                    fontFamily = InstrumentSerifFamily,
                    style = MaterialTheme.typography.headlineMedium,
                    color = colors.textPrimary
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(NovaSpacing.sm)) {
                IconButton(
                    onClick = onOpenQuickActions,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.surfaceGlass)
                        .border(BorderStroke(1.dp, colors.surfaceBorder), CircleShape)
                        .testTag("home_quick_actions_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Bolt,
                        contentDescription = "Quick Actions",
                        tint = colors.accent
                    )
                }
                IconButton(
                    onClick = onOpenProfile,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.surfaceGlass)
                        .border(BorderStroke(1.dp, colors.surfaceBorder), CircleShape)
                        .testTag("home_profile_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = "Profile",
                        tint = colors.textPrimary
                    )
                }
            }
        }

        // Flavor-specific license banner (empty in Play flavor)
        Box(modifier = Modifier.padding(horizontal = NovaSpacing.lg)) {
            AccessKeyBanner(onNavigateToProfile = onOpenProfile)
        }

        Spacer(Modifier.height(NovaSpacing.md))

        // Time-based serif greeting
        Text(
            text = greeting,
            fontFamily = InstrumentSerifFamily,
            style = MaterialTheme.typography.displayMedium,
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = NovaSpacing.xl)
        )
        Spacer(Modifier.height(NovaSpacing.xs))
        Text(
            text = "${appState.personality.displayName} mode · ${appState.language.displayName}",
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )

        Spacer(Modifier.height(NovaSpacing.xl))

        // Hero 3D Orb (~55% width)
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            val orbSize = (maxWidth * 0.56f).coerceIn(180.dp, 260.dp)
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onOpenVoice)
                    .testTag("home_orb_button"),
                contentAlignment = Alignment.Center
            ) {
                LiaOrb3D(
                    state = orbState,
                    size = orbSize,
                    amplitude = amplitude,
                    style = appState.orbStyle,
                    assistantName = appState.assistantName
                )
            }
        }

        Spacer(Modifier.height(NovaSpacing.md))
        Text(
            text = "Tap me to talk",
            fontFamily = InstrumentSerifFamily,
            fontStyle = FontStyle.Italic,
            style = MaterialTheme.typography.headlineMedium,
            color = colors.textSecondary
        )

        Spacer(Modifier.height(NovaSpacing.xl))

        // Primary Talk + Type pills
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = NovaSpacing.xl),
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.md, Alignment.CenterHorizontally)
        ) {
            NovaButton(
                text = "Talk",
                onClick = onOpenVoice,
                style = NovaButtonStyle.PRIMARY,
                icon = Icons.Default.Mic,
                modifier = Modifier.weight(1f),
                testTag = "home_talk_button"
            )
            NovaButton(
                text = "Type",
                onClick = onOpenChat,
                style = NovaButtonStyle.SECONDARY,
                icon = Icons.Default.ChatBubbleOutline,
                modifier = Modifier.weight(1f),
                testTag = "home_type_button"
            )
        }

        Spacer(Modifier.height(NovaSpacing.xxl))

        // Try saying section
        Text(
            text = "TRY SAYING",
            style = MaterialTheme.typography.labelMedium,
            color = colors.accent,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = NovaSpacing.lg)
        )
        Spacer(Modifier.height(NovaSpacing.sm))

        LazyRow(
            state = rowState,
            contentPadding = PaddingValues(horizontal = NovaSpacing.lg),
            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.md),
            modifier = Modifier.fillMaxWidth()
        ) {
            itemsIndexed(tryCards) { index, item ->
                val rotation by remember {
                    derivedStateOf {
                        if (reducedMotion) 0f
                        else {
                            val layoutInfo = rowState.layoutInfo
                            val info = layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
                            if (info == null) 0f
                            else {
                                val center = layoutInfo.viewportEndOffset / 2f
                                val itemCenter = info.offset + info.size / 2f
                                ((itemCenter - center) / center).coerceIn(-1f, 1f) * -6f
                            }
                        }
                    }
                }

                NovaGlassCard(
                    modifier = Modifier
                        .width(204.dp)
                        .graphicsLayer {
                            rotationY = rotation
                            cameraDistance = 12f * density
                        },
                    onClick = {
                        when (item.action) {
                            "FORGE" -> onOpenForge()
                            "CHAT" -> onOpenChat()
                            "QUICK" -> onOpenQuickActions()
                            else -> onOpenVoice()
                        }
                    }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (item.action == "FORGE") Icons.Default.Web else Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = colors.accent,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(NovaSpacing.sm))
                        Text(
                            text = item.label,
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.accent
                        )
                    }
                    Spacer(Modifier.height(NovaSpacing.sm))
                    Text(
                        text = "\"${item.phrase}\"",
                        fontFamily = InstrumentSerifFamily,
                        fontStyle = FontStyle.Italic,
                        style = MaterialTheme.typography.headlineMedium,
                        color = colors.textPrimary
                    )
                }
            }
        }
    }
}
