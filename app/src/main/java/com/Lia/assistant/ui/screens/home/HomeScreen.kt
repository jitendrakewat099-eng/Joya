package com.Lia.assistant.ui.screens.home

import android.content.Context
import android.os.BatteryManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NetworkCell
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.Lia.assistant.data.AssistantBrand
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.license.AccessKeyBanner
import com.Lia.assistant.core.SelectedStoryMediaStore
import com.Lia.assistant.ui.components.JoyaHubTab
import com.Lia.assistant.ui.components.JoyaPowerHubSheet
import com.Lia.assistant.ui.components.SoftRaisedCard
import com.Lia.assistant.ui.components.SoftScreenHeader
import com.Lia.assistant.ui.components.StoryComposerSheet
import com.Lia.assistant.ui.components.launchStoryWithFeedback
import com.Lia.assistant.ui.components.rememberWakeStandbyToggle
import com.Lia.assistant.ui.theme.LocalBottomBarInset
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import com.Lia.assistant.ui.theme.NovaSpacing
import com.Lia.assistant.ui.theme.nightSky
import com.Lia.assistant.voice.IdentityResponder
import com.Lia.assistant.voice.JoyaMood
import com.Lia.assistant.voice.JoyaMoodController
import com.Lia.assistant.voice.NetworkResilience
import com.Lia.assistant.voice.StandbyState
import com.Lia.assistant.voice.VoiceForegroundService
import com.Lia.assistant.voice.VoiceServiceMode
import com.Lia.assistant.voice.VoiceSessionManager
import com.Lia.assistant.voice.WakeWordStandbyManager
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private fun hinglishGreetingPrefix(): String {
    val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata"))
    return when (cal.get(Calendar.HOUR_OF_DAY)) {
        in 0..4 -> "Abhi tak jaag rahe ho,"
        in 5..11 -> "Good morning,"
        in 12..16 -> "Namaste,"
        in 17..20 -> "Good evening,"
        else -> "Abhi tak jaag rahe ho,"
    }
}

private fun istDateParts(): Pair<String, String> {
    val tz = TimeZone.getTimeZone("Asia/Kolkata")
    val dayFmt = SimpleDateFormat("d", Locale.ENGLISH).apply { timeZone = tz }
    val subFmt = SimpleDateFormat("EEE, MMM", Locale.ENGLISH).apply { timeZone = tz }
    val now = Date()
    return dayFmt.format(now) to subFmt.format(now)
}

private fun readBatteryPercent(context: Context): Int {
    return runCatching {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(0, 100) ?: -1
    }.getOrDefault(-1)
}

@Composable
fun HomeScreen(
    appState: NovaAppState,
    onOpenVoice: () -> Unit,
    onOpenChat: (String?) -> Unit,
    onOpenWrite: () -> Unit,
    onOpenSketch: () -> Unit,
    onOpenProfile: () -> Unit,
    onOpenQuickActions: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current
    val bottomBarInset = LocalBottomBarInset.current
    val haptics = LocalHapticFeedback.current

    val orbState by VoiceSessionManager.state.collectAsStateWithLifecycle()
    val amplitude by VoiceSessionManager.amplitude.collectAsStateWithLifecycle()
    val statusText by VoiceSessionManager.statusText.collectAsStateWithLifecycle()
    val lastError by VoiceSessionManager.lastError.collectAsStateWithLifecycle()
    val serviceMode by VoiceForegroundService.mode.collectAsStateWithLifecycle()
    val standbyState by WakeWordStandbyManager.state.collectAsStateWithLifecycle()
    val currentMood by JoyaMoodController.mood.collectAsStateWithLifecycle()
    val onToggleWakeStandby = rememberWakeStandbyToggle(appState)

    var signalBars by remember { mutableIntStateOf(NetworkResilience.signalBars(context)) }
    var batteryPct by remember { mutableIntStateOf(readBatteryPercent(context)) }
    var quickInput by remember { mutableStateOf("") }
    var showStorySheet by remember { mutableStateOf(false) }
    var storyDraftSong by remember { mutableStateOf("") }
    var storyDraftMention by remember { mutableStateOf("") }
    var showPowerHub by remember { mutableStateOf(false) }
    var powerHubTab by remember { mutableStateOf(JoyaHubTab.STORIES) }
    val selectedStoryUri by SelectedStoryMediaStore.selectedUri.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        SelectedStoryMediaStore.pickerRequests.collect { req ->
            storyDraftSong = req.musicQuery
            storyDraftMention = req.mentionHandle
            showStorySheet = true
        }
    }

    LaunchedEffect(context) {
        while (true) {
            signalBars = NetworkResilience.signalBars(context)
            batteryPct = readBatteryPercent(context)
            delay(5_000L)
        }
    }

    val entrance = remember { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) entrance.snapTo(1f)
        else entrance.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
    }

    val assistantName = appState.assistantName.ifBlank { AssistantBrand.NAME }
    val displayUserName = appState.userName.ifBlank { IdentityResponder.DEFAULT_OWNER_NAME }
    val (dateDay, dateSub) = remember { istDateParts() }
    val greetingPrefix = remember { hinglishGreetingPrefix() }

    val isStandbyActive = standbyState == StandbyState.LISTENING_FOR_WAKE
    val isLiveNow = serviceMode == VoiceServiceMode.LIVE

    val orbInteraction = remember { MutableInteractionSource() }
    val orbPressed by orbInteraction.collectIsPressedAsState()
    val orbPressScale by animateFloatAsState(
        targetValue = if (orbPressed && !reducedMotion) 0.96f else 1f,
        animationSpec = spring(stiffness = 560f, dampingRatio = 0.72f),
        label = "homeOrbScale"
    )

    val moodTitle = when (currentMood) {
        JoyaMood.HAPPY -> "Pyaar bhari"
        JoyaMood.PLAYFUL_POUT -> "Thoda nakhra"
        JoyaMood.SOFT_SMILE -> "Maan gayi"
    }
    val moodSubtitle = when (currentMood) {
        JoyaMood.HAPPY -> "Sab badhiya"
        JoyaMood.PLAYFUL_POUT -> "Manao na"
        JoyaMood.SOFT_SMILE -> "Khush hoon"
    }
    val signalTitle = when {
        signalBars <= 0 -> "Offline"
        signalBars <= 2 -> "$signalBars bar"
        else -> "$signalBars/4"
    }
    val signalSub = when {
        signalBars <= 0 -> "Queue safe"
        signalBars <= 2 -> "Slow-net on"
        else -> "Strong net"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nightSky(colors.accent)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(bottom = bottomBarInset + 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SoftScreenHeader(
            title = assistantName,
            onMenu = onOpenSettings,
            onBell = onOpenQuickActions
        )

        // Flavor-specific banner (no-op in play/debug)
        Box(modifier = Modifier.padding(horizontal = NovaSpacing.md)) {
            AccessKeyBanner(onNavigateToProfile = onOpenProfile)
        }

        // Greeting row + right status pill (24/7 energy / battery telemetry)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = NovaSpacing.lg, vertical = 4.dp)
                .graphicsLayer { alpha = entrance.value },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = greetingPrefix,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    ),
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = displayUserName,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 27.sp,
                        letterSpacing = (-0.5).sp
                    ),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Right floating telemetry pill (toggles 24/7 standby)
            val dotColor = when {
                isLiveNow -> colors.accent
                isStandbyActive -> colors.success
                else -> Color(0xFFFFB020)
            }
            SoftRaisedCard(
                shape = RoundedCornerShape(18.dp),
                elevation = 8.dp,
                padding = PaddingValues(horizontal = 12.dp, vertical = 9.dp),
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onToggleWakeStandby(!appState.wakeWordEnabled)
                },
                modifier = Modifier
                    .width(96.dp)
                    .testTag("home_24x7_standby_pill")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = "24/7 Live Status",
                        tint = dotColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Column {
                        Text(
                            text = if (batteryPct in 0..100) "$batteryPct%" else "Live",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 13.sp
                            ),
                            color = colors.textPrimary,
                            maxLines = 1
                        )
                        Text(
                            text = when {
                                isLiveNow -> "24/7 On"
                                isStandbyActive -> "Standby"
                                else -> "Tap On"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            color = colors.textSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Center Hero Neural Constellation Orb with concentric radial-tick ring
        Box(
            modifier = Modifier
                .size(292.dp)
                .graphicsLayer {
                    val s = (if (reducedMotion) 1f else 0.94f + 0.06f * entrance.value) * orbPressScale
                    scaleX = s
                    scaleY = s
                }
                .semantics { contentDescription = "Tap to talk live with $assistantName" }
                .clip(CircleShape)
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
            JoyaConstellationOrb(
                orbState = orbState,
                amplitude = amplitude,
                reducedMotion = reducedMotion,
                modifier = Modifier.fillMaxSize()
            )
        }

        val pillMessage = lastError?.takeIf { it.isNotBlank() }
            ?: statusText.takeIf { orbState != NovaOrbState.IDLE && it.isNotBlank() }
        if (pillMessage != null) {
            val isErrorPill = !lastError.isNullOrBlank() || orbState == NovaOrbState.ERROR
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .padding(horizontal = NovaSpacing.lg)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        if (isErrorPill) colors.error.copy(alpha = 0.14f)
                        else colors.accent.copy(alpha = 0.12f)
                    )
                    .border(
                        width = 1.dp,
                        color = if (isErrorPill) colors.error.copy(alpha = 0.45f)
                        else colors.accent.copy(alpha = 0.30f),
                        shape = RoundedCornerShape(16.dp)
                    )
                    .then(
                        if (isErrorPill) {
                            Modifier.clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onOpenVoice()
                            }
                        } else {
                            Modifier
                        }
                    )
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .testTag("home_voice_status_pill"),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = pillMessage,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = if (isErrorPill) colors.error else colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        // 4 Raised Quick-Action Pills: Gaane / Story / Padhai / Journal
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = NovaSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuickPillButton(
                label = "Gaane",
                icon = Icons.Filled.MusicNote,
                modifier = Modifier.weight(1f),
                testTag = "home_pill_gaane",
                onClick = { onOpenChat("Mood ke hisaab se achhe Hindi gaane suggest karo") }
            )
            QuickPillButton(
                label = "Story",
                icon = Icons.Filled.PhotoCamera,
                modifier = Modifier.weight(1f),
                testTag = "home_pill_story",
                onClick = {
                    storyDraftSong = SelectedStoryMediaStore.selectedSong.value
                    storyDraftMention = SelectedStoryMediaStore.selectedMention.value
                    showStorySheet = true
                }
            )
            QuickPillButton(
                label = "Padhai",
                icon = Icons.Filled.MenuBook,
                modifier = Modifier.weight(1f),
                testTag = "home_pill_padhai",
                onClick = { onOpenChat("Aaj ka simple aur fast study plan bana do") }
            )
            QuickPillButton(
                label = "Journal",
                icon = Icons.Filled.Create,
                modifier = Modifier.weight(1f),
                testTag = "home_pill_journal",
                onClick = onOpenWrite
            )
        }

        Spacer(Modifier.height(8.dp))

        // 3D Power Row: Pattern Lock / Fresh Stories / 3D Hub
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = NovaSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuickPillButton(
                label = "Pattern",
                icon = Icons.Filled.Lock,
                modifier = Modifier.weight(1f),
                testTag = "home_pill_pattern",
                onClick = {
                    powerHubTab = JoyaHubTab.PATTERN
                    showPowerHub = true
                }
            )
            QuickPillButton(
                label = "Kahani",
                icon = Icons.Filled.MenuBook,
                modifier = Modifier.weight(1f),
                testTag = "home_pill_kahani",
                onClick = {
                    powerHubTab = JoyaHubTab.STORIES
                    showPowerHub = true
                }
            )
            QuickPillButton(
                label = "3D Hub",
                icon = Icons.Filled.AutoAwesome,
                modifier = Modifier.weight(1f),
                testTag = "home_pill_3d_hub",
                onClick = {
                    powerHubTab = JoyaHubTab.CONTROLS
                    showPowerHub = true
                }
            )
        }

        Spacer(Modifier.height(12.dp))

        // 3 Raised Info Cards: Signal (real) / Aaj (real IST) / Mood (real)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = NovaSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            InfoMetricCard(
                label = "Signal",
                icon = Icons.Filled.NetworkCell,
                value = signalTitle,
                subtitle = signalSub,
                accentHint = if (signalBars <= 2) colors.warning else colors.accent,
                modifier = Modifier.weight(1f),
                onClick = onOpenQuickActions
            )
            InfoMetricCard(
                label = "Aaj",
                icon = Icons.Filled.CalendarToday,
                value = dateDay,
                subtitle = dateSub,
                accentHint = colors.textSecondary,
                modifier = Modifier.weight(1f),
                onClick = onOpenQuickActions
            )
            InfoMetricCard(
                label = "Mood",
                icon = Icons.Filled.Favorite,
                value = moodTitle,
                subtitle = moodSubtitle,
                accentHint = colors.lotus,
                showHeartGlow = true,
                modifier = Modifier.weight(1f),
                onClick = onOpenProfile
            )
        }

        Spacer(Modifier.height(14.dp))

        // Frosted Quick-Ask Input Pill
        val inputShape = RoundedCornerShape(28.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = NovaSpacing.md)
                .height(54.dp)
                .shadow(
                    elevation = if (colors.isDark) 6.dp else 10.dp,
                    shape = inputShape,
                    ambientColor = colors.depthShadow,
                    spotColor = colors.depthShadow
                )
                .clip(inputShape)
                .background(
                    if (colors.isDark) colors.surfaceGlass else Color(0xFFDDE8F7).copy(alpha = 0.85f)
                )
                .border(
                    BorderStroke(1.2.dp, Color.White.copy(alpha = if (colors.isDark) 0.16f else 0.9f)),
                    inputShape
                )
                .padding(start = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onOpenSketch)
                    .testTag("home_attach_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.AttachFile,
                    contentDescription = "Scan or attach",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
            BasicTextField(
                value = quickInput,
                onValueChange = { quickInput = it },
                singleLine = true,
                cursorBrush = SolidColor(colors.accent),
                textStyle = MaterialTheme.typography.bodyMedium.copy(
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Medium
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = {
                    val text = quickInput.trim()
                    quickInput = ""
                    onOpenChat(text.ifEmpty { null })
                }),
                decorationBox = { inner ->
                    Box(modifier = Modifier.fillMaxWidth()) {
                        if (quickInput.isEmpty()) {
                            Text(
                                text = "$assistantName se kuchh bhi poochho...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary.copy(alpha = 0.82f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        inner()
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp)
                    .testTag("home_quick_ask_input")
            )
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .shadow(4.dp, CircleShape, ambientColor = colors.depthShadow)
                    .clip(CircleShape)
                    .background(Color.White)
                    .clickable(role = Role.Button) {
                        val text = quickInput.trim()
                        quickInput = ""
                        onOpenChat(text.ifEmpty { null })
                    }
                    .testTag("home_quick_ask_send"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send to $assistantName",
                    tint = colors.textPrimary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }

    if (showStorySheet) {
        StoryComposerSheet(
            initialUri = selectedStoryUri,
            initialSong = storyDraftSong,
            initialMention = storyDraftMention,
            onDismiss = { showStorySheet = false },
            onLaunchStory = { uri, song, mention ->
                launchStoryWithFeedback(context, uri, song, mention)
            }
        )
    }

    if (showPowerHub) {
        JoyaPowerHubSheet(
            appState = appState,
            initialTab = powerHubTab,
            onDismiss = { showPowerHub = false },
            onLightingChanged = { }
        )
    }
}

@Composable
private fun QuickPillButton(
    label: String,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalNovaColors.current
    SoftRaisedCard(
        shape = RoundedCornerShape(22.dp),
        elevation = 8.dp,
        padding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
        onClick = onClick,
        modifier = modifier.testTag(testTag)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.accent,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp
                ),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun InfoMetricCard(
    label: String,
    icon: ImageVector,
    value: String,
    subtitle: String,
    accentHint: Color,
    showHeartGlow: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalNovaColors.current
    SoftRaisedCard(
        shape = RoundedCornerShape(22.dp),
        elevation = 8.dp,
        padding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        onClick = onClick,
        modifier = modifier.height(104.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (showHeartGlow) {
                Icon(
                    imageVector = Icons.Filled.Favorite,
                    contentDescription = null,
                    tint = colors.lotus.copy(alpha = 0.22f),
                    modifier = Modifier
                        .size(48.dp)
                        .align(Alignment.Center)
                )
            }
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentHint,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 11.sp
                        ),
                        color = colors.textSecondary,
                        maxLines = 1
                    )
                }
                Column {
                    Text(
                        text = value,
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = if (value.length > 7) 14.sp else 18.sp
                        ),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun JoyaConstellationOrb(
    orbState: NovaOrbState,
    amplitude: Float,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = LocalNovaColors.current
    val haloColor = when (orbState) {
        NovaOrbState.LISTENING, NovaOrbState.CONNECTING -> colors.accent
        NovaOrbState.SPEAKING -> Color(0xFFFF6D8A)
        NovaOrbState.ERROR -> colors.error
        else -> Color(0xFFFF7A97)
    }
    val rotation by if (reducedMotion) {
        remember { mutableStateOf(0f) }
    } else {
        rememberInfiniteTransition(label = "orbRot").animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(26_000, easing = LinearEasing)),
            label = "rotDeg"
        )
    }
    val pulse by if (reducedMotion) {
        remember { mutableStateOf(0.5f) }
    } else {
        rememberInfiniteTransition(label = "orbPulse").animateFloat(
            initialValue = 0.2f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1900), RepeatMode.Reverse),
            label = "pulseVal"
        )
    }

    val nodes = remember {
        List(28) { i ->
            val a = i * 2.39996f
            val r = 0.16f + (i / 28f) * 0.68f
            Offset(cos(a) * r, sin(a) * r)
        }
    }

    Canvas(modifier = modifier) {
        val cx = size.width / 2f
        val cy = size.height / 2f
        val minDim = size.minDimension
        val sphereR = minDim * 0.305f
        val ampBoost = (amplitude.coerceIn(0f, 1f)) * 10.dp.toPx()

        // Outer soft radar circles
        drawCircle(
            color = haloColor.copy(alpha = 0.12f),
            radius = minDim * 0.485f,
            center = Offset(cx, cy),
            style = Stroke(width = 1.dp.toPx())
        )
        drawCircle(
            color = colors.accent.copy(alpha = 0.16f),
            radius = minDim * 0.435f,
            center = Offset(cx, cy),
            style = Stroke(width = 1.dp.toPx())
        )

        // Concentric radial tick ring
        val tickCount = 72
        val innerTick = sphereR + 10.dp.toPx()
        for (i in 0 until tickCount) {
            val angleDeg = i * (360f / tickCount) + rotation * 0.15f
            val rad = angleDeg * (PI / 180.0)
            val isMajor = i % 3 == 0
            val wave = ((sin((i * 0.45f) + rotation * 0.08f) + 1f) * 0.5f)
            val len = (if (isMajor) 14.dp.toPx() else 8.dp.toPx()) + wave * 6.dp.toPx() + ampBoost * wave
            val start = Offset(
                cx + (cos(rad) * innerTick).toFloat(),
                cy + (sin(rad) * innerTick).toFloat()
            )
            val end = Offset(
                cx + (cos(rad) * (innerTick + len)).toFloat(),
                cy + (sin(rad) * (innerTick + len)).toFloat()
            )
            drawLine(
                color = haloColor.copy(alpha = if (isMajor) 0.55f else 0.30f),
                start = start,
                end = end,
                strokeWidth = if (isMajor) 1.6.dp.toPx() else 1.dp.toPx(),
                cap = StrokeCap.Round
            )
        }

        // Glowing rose/blue halo around core sphere
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    haloColor.copy(alpha = 0.38f + pulse * 0.22f),
                    haloColor.copy(alpha = 0.08f),
                    Color.Transparent
                ),
                center = Offset(cx, cy),
                radius = sphereR + 28.dp.toPx()
            ),
            radius = sphereR + 28.dp.toPx(),
            center = Offset(cx, cy)
        )

        // Core obsidian sphere
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF1A1014), Color(0xFF0A0608)),
                center = Offset(cx - sphereR * 0.2f, cy - sphereR * 0.2f),
                radius = sphereR * 1.15f
            ),
            radius = sphereR,
            center = Offset(cx, cy)
        )
        drawCircle(
            color = haloColor.copy(alpha = 0.85f),
            radius = sphereR + 1.5.dp.toPx(),
            center = Offset(cx, cy),
            style = Stroke(width = 2.6.dp.toPx())
        )

        // Subtle orbital gold ellipses
        drawOval(
            color = Color(0xFFFFB86B).copy(alpha = 0.28f),
            topLeft = Offset(cx - sphereR * 0.78f, cy - sphereR * 0.26f),
            size = androidx.compose.ui.geometry.Size(sphereR * 1.56f, sphereR * 0.52f),
            style = Stroke(width = 1.dp.toPx())
        )

        // Rotating golden neural constellation inside the core sphere
        val rotRad = rotation * (PI / 180.0)
        val c = cos(rotRad).toFloat()
        val s = sin(rotRad).toFloat()
        val pts = nodes.map { p ->
            val rx = p.x * c - p.y * s
            val ry = p.x * s + p.y * c
            Offset(cx + rx * sphereR * 0.82f, cy + ry * sphereR * 0.82f)
        }
        for (i in pts.indices) {
            for (j in i + 1 until pts.size) {
                val dx = pts[i].x - pts[j].x
                val dy = pts[i].y - pts[j].y
                val distSq = dx * dx + dy * dy
                val maxD = sphereR * 0.52f
                if (distSq < maxD * maxD) {
                    val alpha = (1f - distSq / (maxD * maxD)) * 0.48f
                    drawLine(
                        color = Color(0xFFFFB86B).copy(alpha = alpha),
                        start = pts[i],
                        end = pts[j],
                        strokeWidth = 0.8.dp.toPx()
                    )
                }
            }
        }
        pts.forEachIndexed { idx, p ->
            drawCircle(
                color = if (idx % 3 == 0) Color(0xFFFFE1A8) else Color(0xFFFFA958),
                radius = (if (idx % 4 == 0) 2.2.dp else 1.4.dp).toPx(),
                center = p
            )
        }
    }
}
