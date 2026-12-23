package com.Lia.assistant.ui.screens.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.license.AccessKeyBanner
import com.Lia.assistant.ui.fx.ZoyaAuraState
import com.Lia.assistant.ui.fx.ZoyaOverlayScaffold
import com.Lia.assistant.ui.theme.LocalBottomBarInset
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import com.Lia.assistant.ui.theme.NovaRadii
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.ui.theme.depthSurface
import com.Lia.assistant.voice.AppLockPolicyController
import com.Lia.assistant.voice.IdentityResponder
import com.Lia.assistant.voice.NetworkResilience
import com.Lia.assistant.voice.OfflineMessageQueue
import com.Lia.assistant.voice.OfflineSearchQueue
import com.Lia.assistant.voice.VoiceSessionManager
import kotlinx.coroutines.delay
import kotlin.math.sin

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
    val orbState by VoiceSessionManager.state.collectAsStateWithLifecycle()
    val amplitude by VoiceSessionManager.amplitude.collectAsStateWithLifecycle()

    var askInput by remember { mutableStateOf("") }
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

    val displayUserName = appState.userName.ifBlank { IdentityResponder.DEFAULT_OWNER_NAME }

    val pulseAlpha = if (reducedMotion) {
        0.55f
    } else {
        val infinite = rememberInfiniteTransition(label = "homeGlow")
        val p by infinite.animateFloat(
            initialValue = 0.42f,
            targetValue = 0.85f,
            animationSpec = infiniteRepeatable(tween(2200), RepeatMode.Reverse),
            label = "micPulse"
        )
        p
    }

    val ringEndColor by animateColorAsState(
        targetValue = when (orbState) {
            NovaOrbState.LISTENING -> Color(0xFF22D3EE)
            NovaOrbState.SPEAKING -> Color(0xFF00E5FF)
            NovaOrbState.ERROR -> colors.error
            else -> colors.accentSecondary
        },
        animationSpec = tween(420),
        label = "homeRingColor"
    )

    val bgPrimary = Color(0xFF070B14)
    val purpleGlow = Color(0xFF7C4DFF)
    val pinkGlow = ringEndColor

    fun submitAskBar() {
        val trimmed = askInput.trim()
        askInput = ""
        onOpenChat(trimmed.ifEmpty { null })
    }

    val auraState = when {
        isOfflineQueued || signalBars == 0 -> ZoyaAuraState.OFFLINE_QUEUED
        orbState == NovaOrbState.SPEAKING -> ZoyaAuraState.SPEAKING
        orbState == NovaOrbState.LISTENING || orbState == NovaOrbState.CONNECTING || orbState == NovaOrbState.THINKING ->
            ZoyaAuraState.LISTENING
        else -> ZoyaAuraState.IDLE
    }

    ZoyaOverlayScaffold(
        auraState = auraState,
        signalBars = signalBars,
        isOfflineQueued = isOfflineQueued,
        isLocked = isLocked,
        assistantLabel = appState.assistantName.ifBlank { "Zoya" },
        trailingActions = {
            IconButton(
                onClick = onOpenQuickActions,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)), CircleShape)
                    .testTag("home_quick_actions_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Bolt,
                    contentDescription = "Quick Actions",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(
                onClick = onOpenProfile,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)), CircleShape)
                    .testTag("home_profile_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = "Profile",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF10192E),
                            bgPrimary,
                            bgPrimary
                        )
                    )
                )
        ) {
            val heroHeight = (maxHeight * 0.36f).coerceIn(200.dp, 310.dp)
            val micOuterSize = (maxWidth * 0.34f).coerceIn(124.dp, 148.dp)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = bottomBarInset + NovaSpacing.md),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Hero area header & glowing waves kept in exact same position over the full-screen photo
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(heroHeight + micOuterSize * 0.36f)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(heroHeight)
                        .align(Alignment.TopCenter)
                ) {
                    // Glowing sweeping purple-pink waves along the bottom horizon
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .align(Alignment.BottomCenter)
                    ) {
                        val w = size.width
                        val h = size.height
                        val waveFill = Path().apply {
                            moveTo(0f, h * 0.28f)
                            cubicTo(
                                w * 0.22f, h * 0.82f,
                                w * 0.36f, h * 0.16f,
                                w * 0.50f, h * 0.18f
                            )
                            cubicTo(
                                w * 0.64f, h * 0.16f,
                                w * 0.78f, h * 0.82f,
                                w, h * 0.28f
                            )
                            lineTo(w, h)
                            lineTo(0f, h)
                            close()
                        }
                        drawPath(
                            path = waveFill,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    purpleGlow.copy(alpha = 0.22f),
                                    bgPrimary.copy(alpha = 0.28f),
                                    Color.Transparent
                                )
                            )
                        )

                        val waveLine = Path().apply {
                            moveTo(0f, h * 0.28f)
                            cubicTo(
                                w * 0.22f, h * 0.82f,
                                w * 0.36f, h * 0.16f,
                                w * 0.50f, h * 0.18f
                            )
                            cubicTo(
                                w * 0.64f, h * 0.16f,
                                w * 0.78f, h * 0.82f,
                                w, h * 0.28f
                            )
                        }
                        drawPath(
                            path = waveLine,
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    purpleGlow.copy(alpha = 0.9f),
                                    pinkGlow.copy(alpha = 0.95f),
                                    purpleGlow.copy(alpha = 0.9f)
                                )
                            ),
                            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                        )

                        // Soft secondary echo wave
                        val echoLine = Path().apply {
                            moveTo(0f, h * 0.44f)
                            cubicTo(
                                w * 0.24f, h * 0.94f,
                                w * 0.38f, h * 0.32f,
                                w * 0.50f, h * 0.34f
                            )
                            cubicTo(
                                w * 0.62f, h * 0.32f,
                                w * 0.76f, h * 0.94f,
                                w, h * 0.44f
                            )
                        }
                        drawPath(
                            path = echoLine,
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    purpleGlow.copy(alpha = 0.28f),
                                    pinkGlow.copy(alpha = 0.38f),
                                    purpleGlow.copy(alpha = 0.28f)
                                )
                            ),
                            style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }

                    // Clean spacious greeting without static photo clutter
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = NovaSpacing.sm, vertical = NovaSpacing.md),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Spacer(Modifier.height(NovaSpacing.md))
                        Text(
                            text = "Hi, $displayUserName",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "हाँ, बोलिए क्या काम है? क्या-क्या करना चाहते हैं?",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = FontWeight.Medium
                            ),
                            color = Color(0xFF94A3B8),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // Big round glowing Mic Button sitting right over the glowing wave horizon
                Box(
                    modifier = Modifier
                        .size(micOuterSize + 32.dp)
                        .align(Alignment.BottomCenter)
                        .offset(y = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    // Ambient purple-pink halo behind button
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    purpleGlow.copy(alpha = pulseAlpha * 0.52f),
                                    pinkGlow.copy(alpha = pulseAlpha * 0.24f),
                                    Color.Transparent
                                )
                            ),
                            radius = size.minDimension * 0.5f
                        )
                    }

                    // Glowing ring + glossy dark center
                    Box(
                        modifier = Modifier
                            .size(micOuterSize)
                            .depthSurface(CircleShape, elevation = 16.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(pinkGlow, purpleGlow, Color(0xFF6366F1))
                                )
                            )
                            .clickable(role = Role.Button, onClick = onOpenVoice)
                            .testTag("home_orb_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(micOuterSize - 10.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.radialGradient(
                                        colors = listOf(
                                            Color(0xFF281A52),
                                            Color(0xFF120C2B),
                                            Color(0xFF0A071A)
                                        )
                                    )
                                )
                                .border(
                                    BorderStroke(1.2.dp, Color.White.copy(alpha = 0.22f)),
                                    CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Mic,
                                contentDescription = "Tap to talk to ${appState.assistantName}",
                                tint = Color.White,
                                modifier = Modifier.size((micOuterSize * 0.36f).coerceIn(42.dp, 54.dp))
                            )
                        }
                    }
                }
            }

            // Main content constrained comfortably on tablets/foldables
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .padding(horizontal = NovaSpacing.lg),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(NovaSpacing.sm))

                Text(
                    text = "Tap to talk",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.2.sp
                    ),
                    color = colors.textPrimary,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(NovaSpacing.sm))

                // Subtle purple dot waveform bar under "Tap to talk"
                HomeMicTickWave(
                    color = purpleGlow,
                    highlight = pinkGlow,
                    amplitude = amplitude,
                    reducedMotion = reducedMotion,
                    modifier = Modifier
                        .width(180.dp)
                        .height(20.dp)
                )

                // Flavor-specific license banner (no-op in play flavor and debug bypass)
                AccessKeyBanner(onNavigateToProfile = onOpenProfile)

                Spacer(Modifier.height(NovaSpacing.md))

                // Rounded "Ask me anything" bar with purple send button on the right
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .depthSurface(RoundedCornerShape(NovaRadii.pill), elevation = 10.dp)
                        .clip(RoundedCornerShape(NovaRadii.pill))
                        .background(colors.surfaceGlass)
                        .border(
                            BorderStroke(
                                1.2.dp,
                                Brush.horizontalGradient(
                                    listOf(
                                        purpleGlow.copy(alpha = 0.55f),
                                        colors.surfaceBorder,
                                        pinkGlow.copy(alpha = 0.45f)
                                    )
                                )
                            ),
                            RoundedCornerShape(NovaRadii.pill)
                        )
                        .padding(start = NovaSpacing.sm, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(purpleGlow.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = Color(0xFFC4A1FF),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(NovaSpacing.sm))
                    BasicTextField(
                        value = askInput,
                        onValueChange = { askInput = it },
                        singleLine = true,
                        cursorBrush = SolidColor(purpleGlow),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.textPrimary),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { submitAskBar() }),
                        decorationBox = { inner ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (askInput.isEmpty()) {
                                    Text(
                                        text = "Ask me anything",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = colors.textSecondary.copy(alpha = 0.78f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                inner()
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_ask_input")
                    )
                    Spacer(Modifier.width(NovaSpacing.xs))
                    IconButton(
                        onClick = { submitAskBar() },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(purpleGlow, Color(0xFF6D28D9))
                                )
                            )
                            .testTag("home_ask_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send question",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(Modifier.height(NovaSpacing.lg))

                // Three equal-height glowing action cards: Chat, Create Image, Write
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Max),
                    horizontalArrangement = Arrangement.spacedBy(NovaSpacing.sm)
                ) {
                    HomeActionCard(
                        icon = Icons.AutoMirrored.Filled.Chat,
                        iconTint = Color(0xFF7CA7FF),
                        title = "Chat",
                        subtitle = "Instant answers",
                        testTag = "home_card_chat",
                        onClick = { onOpenChat(null) },
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    HomeActionCard(
                        icon = Icons.Default.Image,
                        iconTint = Color(0xFFC4B5FD),
                        title = "Create Image",
                        subtitle = "Photos into sketches",
                        testTag = "home_card_create_image",
                        onClick = onOpenSketch,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    HomeActionCard(
                        icon = Icons.Default.Description,
                        iconTint = Color(0xFFE879F9),
                        title = "Write",
                        subtitle = "Notes, code, content",
                        testTag = "home_card_write",
                        onClick = onOpenWrite,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }

                Spacer(Modifier.height(NovaSpacing.sm))
            }
        }
        }
    }
}

@Composable
private fun HomeActionCard(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalNovaColors.current
    val shape = RoundedCornerShape(NovaRadii.md)
    Column(
        modifier = modifier
            .depthSurface(shape, elevation = 6.dp)
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        colors.surfaceRaised.copy(alpha = 0.86f),
                        colors.surface.copy(alpha = 0.92f)
                    )
                )
            )
            .border(BorderStroke(1.dp, colors.surfaceBorder), shape)
            .clickable(role = Role.Button, onClick = onClick)
            .testTag(testTag)
            .padding(horizontal = 8.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(iconTint.copy(alpha = 0.16f))
                .border(BorderStroke(1.dp, iconTint.copy(alpha = 0.32f)), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.height(NovaSpacing.sm))
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = colors.textPrimary,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp, lineHeight = 13.sp),
            color = colors.textSecondary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun HomeMicTickWave(
    color: Color,
    highlight: Color,
    amplitude: Float,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val phase = if (reducedMotion) {
        0f
    } else {
        val infinite = rememberInfiniteTransition(label = "tickWave")
        val p by infinite.animateFloat(
            initialValue = 0f,
            targetValue = 6.28318f,
            animationSpec = infiniteRepeatable(tween(2400), RepeatMode.Restart),
            label = "tickPhase"
        )
        p
    }
    Canvas(modifier = modifier) {
        val count = 25
        val step = size.width / (count - 1).coerceAtLeast(1)
        val midY = size.height / 2f
        val activeAmp = amplitude.coerceIn(0.1f, 1f)
        repeat(count) { i ->
            val x = i * step
            val isMajor = i == 3 || i == count / 2 || i == count - 4
            val wave = if (reducedMotion) 0.5f else (sin(i * 0.55f + phase) * 0.5f + 0.5f)
            val halfH = if (isMajor) {
                (5.dp.toPx() + wave * 3.dp.toPx() * activeAmp)
            } else {
                (1.2.dp.toPx() + wave * 1.4.dp.toPx() * activeAmp)
            }
            drawLine(
                color = if (isMajor) highlight.copy(alpha = 0.85f) else color.copy(alpha = 0.55f),
                start = Offset(x, midY - halfH),
                end = Offset(x, midY + halfH),
                strokeWidth = if (isMajor) 2.2.dp.toPx() else 1.8.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
    }
}
