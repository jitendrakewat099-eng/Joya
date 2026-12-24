package com.Lia.assistant.ui.screens.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Web
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.license.AccessKeyBanner
import com.Lia.assistant.ui.components.NovaButton
import com.Lia.assistant.ui.components.NovaButtonStyle
import com.Lia.assistant.ui.fx.LiaOrb3D
import com.Lia.assistant.ui.fx.ZoyaAuraState
import com.Lia.assistant.ui.fx.ZoyaOverlayScaffold
import com.Lia.assistant.ui.theme.InstrumentSerifFamily
import com.Lia.assistant.ui.theme.LocalBottomBarInset
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import com.Lia.assistant.ui.theme.NovaRadii
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.ui.theme.depthSurface
import com.Lia.assistant.ui.theme.nightSky
import com.Lia.assistant.ui.theme.rememberDeviceTilt
import com.Lia.assistant.voice.AppLockPolicyController
import com.Lia.assistant.voice.IdentityResponder
import com.Lia.assistant.voice.NetworkResilience
import com.Lia.assistant.voice.OfflineMessageQueue
import com.Lia.assistant.voice.OfflineSearchQueue
import com.Lia.assistant.voice.VoiceSessionManager
import kotlinx.coroutines.delay
import java.util.Calendar

private data class TrySayingPrompt(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val actionPrompt: String?,
    val isSketch: Boolean = false
)

private fun timeBasedGreeting(): String {
    val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when (hour) {
        in 5..11 -> "Good morning"
        in 12..16 -> "Good afternoon"
        else -> "Good evening"
    }
}

@Composable
fun HomeScreen(
    appState: NovaAppState,
    onOpenVoice: () -> Unit,
    onOpenChat: (String?) -> Unit,
    onOpenWrite: () -> Unit,
    onOpenSketch: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenQuickActions: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current
    val bottomBarInset = LocalBottomBarInset.current
    val haptics = LocalHapticFeedback.current

    val orbState by VoiceSessionManager.state.collectAsStateWithLifecycle()
    val amplitude by VoiceSessionManager.amplitude.collectAsStateWithLifecycle()
    val tilt by rememberDeviceTilt(enabled = !reducedMotion)

    var signalBars by remember { mutableStateOf(NetworkResilience.signalBars(context)) }
    var isOfflineQueued by remember {
        mutableStateOf(
            OfflineMessageQueue.pendingCount(context) + OfflineSearchQueue.pendingCount(context) > 0
        )
    }
    var isLocked by remember { mutableStateOf(AppLockPolicyController.isSensitiveLockActive(context)) }

    LaunchedEffect(context) {
        while (true) {
            signalBars = NetworkResilience.signalBars(context)
            isOfflineQueued = OfflineMessageQueue.pendingCount(context) +
                OfflineSearchQueue.pendingCount(context) > 0
            isLocked = AppLockPolicyController.isSensitiveLockActive(context)
            delay(3_000L)
        }
    }

    // Single orchestrated entrance sequence (<= 600ms, staggered by depth)
    val entranceProgress = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            entranceProgress.snapTo(1f)
        } else {
            entranceProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 580, easing = FastOutSlowInEasing)
            )
        }
    }
    val greetingAlpha = ((entranceProgress.value - 0.00f) / 0.45f).coerceIn(0f, 1f)
    val orbAlpha = ((entranceProgress.value - 0.16f) / 0.52f).coerceIn(0f, 1f)
    val controlsAlpha = ((entranceProgress.value - 0.34f) / 0.50f).coerceIn(0f, 1f)
    val cardsAlpha = ((entranceProgress.value - 0.48f) / 0.52f).coerceIn(0f, 1f)

    val assistantName = appState.assistantName.ifBlank { com.Lia.assistant.data.AssistantBrand.NAME }
    val displayUserName = appState.userName.ifBlank { IdentityResponder.DEFAULT_OWNER_NAME }
    val greetingLine = remember(displayUserName) { "${timeBasedGreeting()}, $displayUserName" }

    val ambientTint by animateColorAsState(
        targetValue = when (orbState) {
            NovaOrbState.LISTENING, NovaOrbState.CONNECTING, NovaOrbState.THINKING -> colors.lagoon
            NovaOrbState.SPEAKING -> colors.accent
            NovaOrbState.ERROR -> colors.error
            NovaOrbState.IDLE -> colors.lotus
        },
        animationSpec = tween(420),
        label = "homeAmbientTint"
    )

    val auraState = when {
        isOfflineQueued || signalBars == 0 -> ZoyaAuraState.OFFLINE_QUEUED
        orbState == NovaOrbState.SPEAKING -> ZoyaAuraState.SPEAKING
        orbState == NovaOrbState.LISTENING ||
            orbState == NovaOrbState.CONNECTING ||
            orbState == NovaOrbState.THINKING -> ZoyaAuraState.LISTENING
        else -> ZoyaAuraState.IDLE
    }

    val trySayingItems = remember {
        listOf(
            TrySayingPrompt(
                title = "Website banao",
                subtitle = "3D cafe page",
                icon = Icons.Default.Web,
                actionPrompt = "Ek modern rooftop cafe ki 3D website banao"
            ),
            TrySayingPrompt(
                title = "Mummy ko call",
                subtitle = "Quick dial",
                icon = Icons.Default.Call,
                actionPrompt = "Mummy ko call karne ka shortcut dikhao"
            ),
            TrySayingPrompt(
                title = "Prompt banao",
                subtitle = "Ready to copy",
                icon = Icons.Default.AutoAwesome,
                actionPrompt = "Mere liye ek cinematic 3D video prompt banao"
            ),
            TrySayingPrompt(
                title = "Sketch art",
                subtitle = "Photo studio",
                icon = Icons.Default.Brush,
                actionPrompt = null,
                isSketch = true
            ),
            TrySayingPrompt(
                title = "Write notes",
                subtitle = "Code & shayari",
                icon = Icons.AutoMirrored.Filled.Chat,
                actionPrompt = "Aaj ka short productivity plan aur notes bana do"
            )
        )
    }

    val orbInteraction = remember { MutableInteractionSource() }
    val orbPressed by orbInteraction.collectIsPressedAsState()
    val orbPressScale by animateFloatAsState(
        targetValue = if (orbPressed && !reducedMotion) 0.96f else 1f,
        animationSpec = spring(stiffness = 560f, dampingRatio = 0.72f),
        label = "homeOrbPressScale"
    )

    // Layer 0 + Layer 1: Night sky with stars, parallax tilt, and state-tinted ambient light
    Box(
        modifier = Modifier
            .fillMaxSize()
            .nightSky(ambientTint = ambientTint, tiltX = tilt.x, tiltY = tilt.y)
    ) {
        ZoyaOverlayScaffold(
            auraState = auraState,
            signalBars = signalBars,
            isOfflineQueued = isOfflineQueued,
            isLocked = isLocked,
            assistantLabel = assistantName,
            transparentCanvas = true,
            trailingActions = {
                IconButton(
                    onClick = onOpenQuickActions,
                    modifier = Modifier
                        .depthSurface(CircleShape, elevation = 4.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceGlass)
                        .border(BorderStroke(1.dp, colors.surfaceBorder), CircleShape)
                        .testTag("home_quick_actions_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Bolt,
                        contentDescription = "Quick Actions",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(
                    onClick = onOpenProfile,
                    modifier = Modifier
                        .depthSurface(CircleShape, elevation = 4.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceGlass)
                        .border(BorderStroke(1.dp, colors.surfaceBorder), CircleShape)
                        .testTag("home_profile_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = "Profile",
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val orbSize = (maxWidth * 0.55f).coerceIn(190.dp, 260.dp)
                val rowState = rememberLazyListState()

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = bottomBarInset + NovaSpacing.md),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(Modifier.height(NovaSpacing.lg))

                    // Time-based serif greeting (fades in first)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 560.dp)
                            .padding(horizontal = NovaSpacing.lg)
                            .graphicsLayer {
                                alpha = greetingAlpha
                                if (!reducedMotion) {
                                    translationY = (1f - greetingAlpha) * 14f
                                    translationX = tilt.x * 4.dp.toPx()
                                }
                            },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = greetingLine,
                            fontFamily = InstrumentSerifFamily,
                            style = MaterialTheme.typography.displayMedium,
                            color = colors.textPrimary,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(Modifier.height(NovaSpacing.xl))

                    // Layer 3: Hero 3D pearl orb (~55% screen width)
                    Box(
                        modifier = Modifier
                            .graphicsLayer {
                                alpha = orbAlpha
                                val introScale = if (reducedMotion) 1f else 0.92f + 0.08f * orbAlpha
                                scaleX = introScale * orbPressScale
                                scaleY = introScale * orbPressScale
                                if (!reducedMotion) {
                                    translationX = tilt.x * 10.dp.toPx()
                                    translationY = tilt.y * 8.dp.toPx()
                                }
                            }
                            .clip(CircleShape)
                            .semantics { contentDescription = "Tap to talk to $assistantName" }
                            .clickable(
                                interactionSource = orbInteraction,
                                indication = null,
                                role = Role.Button
                            ) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenVoice()
                            }
                            .testTag("home_orb_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        LiaOrb3D(
                            state = orbState,
                            size = orbSize,
                            amplitude = amplitude,
                            style = appState.orbStyle,
                            assistantName = assistantName
                        )
                    }

                    Spacer(Modifier.height(NovaSpacing.sm))

                    // Italic serif caption under orb + floating pill actions
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 560.dp)
                            .padding(horizontal = NovaSpacing.lg)
                            .graphicsLayer {
                                alpha = controlsAlpha
                                if (!reducedMotion) {
                                    translationY = (1f - controlsAlpha) * 16f
                                }
                            },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Tap me to talk",
                            fontFamily = InstrumentSerifFamily,
                            fontStyle = FontStyle.Italic,
                            style = MaterialTheme.typography.headlineMedium,
                            color = colors.textSecondary,
                            textAlign = TextAlign.Center
                        )

                        Spacer(Modifier.height(NovaSpacing.lg))

                        // Flavor-specific license banner (no-op in play flavor and debug bypass)
                        AccessKeyBanner(onNavigateToProfile = onOpenProfile)

                        // Floating Talk (marigold) & Type (glass) pills
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(
                                NovaSpacing.md,
                                Alignment.CenterHorizontally
                            ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            NovaButton(
                                text = "Talk",
                                onClick = onOpenVoice,
                                style = NovaButtonStyle.PRIMARY,
                                icon = Icons.Default.Mic,
                                modifier = Modifier
                                    .weight(1f)
                                    .depthSurface(RoundedCornerShape(NovaRadii.pill), elevation = 10.dp),
                                testTag = "home_talk_button"
                            )
                            NovaButton(
                                text = "Type",
                                onClick = { onOpenChat(null) },
                                style = NovaButtonStyle.SECONDARY,
                                icon = Icons.AutoMirrored.Filled.Chat,
                                modifier = Modifier
                                    .weight(1f)
                                    .depthSurface(RoundedCornerShape(NovaRadii.pill), elevation = 6.dp),
                                testTag = "home_type_button"
                            )
                        }
                    }

                    Spacer(Modifier.height(NovaSpacing.xl))

                    // "Try saying" horizontal row of 3D-tilting glass cards
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                alpha = cardsAlpha
                                if (!reducedMotion) {
                                    translationY = (1f - cardsAlpha) * 18f
                                }
                            }
                    ) {
                        Text(
                            text = "TRY SAYING",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.accent,
                            modifier = Modifier.padding(horizontal = NovaSpacing.lg)
                        )
                        Spacer(Modifier.height(NovaSpacing.sm))

                        LazyRow(
                            state = rowState,
                            contentPadding = PaddingValues(horizontal = NovaSpacing.lg),
                            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.md),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            itemsIndexed(trySayingItems) { index, item ->
                                val cardRotationY by remember {
                                    derivedStateOf {
                                        if (reducedMotion) return@derivedStateOf 0f
                                        val info = rowState.layoutInfo
                                        val visible = info.visibleItemsInfo.firstOrNull { it.index == index }
                                            ?: return@derivedStateOf 0f
                                        val viewportCenter = (info.viewportStartOffset + info.viewportEndOffset) / 2f
                                        val itemCenter = visible.offset + visible.size / 2f
                                        val norm = ((itemCenter - viewportCenter) / info.viewportEndOffset.coerceAtLeast(1))
                                            .coerceIn(-1f, 1f)
                                        norm * -6f
                                    }
                                }
                                TrySayingGlassCard(
                                    item = item,
                                    rotationYDeg = cardRotationY,
                                    reducedMotion = reducedMotion,
                                    onClick = {
                                        when {
                                            item.isSketch -> onOpenSketch()
                                            item.actionPrompt != null && item.title == "Write notes" -> onOpenWrite()
                                            else -> onOpenChat(item.actionPrompt)
                                        }
                                    }
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(NovaSpacing.md))
                }
            }
        }
    }
}

@Composable
private fun TrySayingGlassCard(
    item: TrySayingPrompt,
    rotationYDeg: Float,
    reducedMotion: Boolean,
    onClick: () -> Unit
) {
    val colors = LocalNovaColors.current
    val haptics = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reducedMotion) 0.96f else 1f,
        animationSpec = spring(stiffness = 560f, dampingRatio = 0.72f),
        label = "tryCardScale"
    )
    val shape = RoundedCornerShape(NovaRadii.md)

    Column(
        modifier = Modifier
            .width(156.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                rotationY = rotationYDeg
                cameraDistance = 12f * density
            }
            .depthSurface(shape = shape, elevation = 6.dp)
            .clip(shape)
            .background(colors.surfaceGlass)
            .border(BorderStroke(1.dp, colors.surfaceBorder), shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = NovaSpacing.md, vertical = NovaSpacing.md),
        verticalArrangement = Arrangement.spacedBy(NovaSpacing.sm)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(colors.accent.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(18.dp)
            )
        }
        Column {
            Text(
                text = item.title,
                style = MaterialTheme.typography.labelLarge,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = item.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
