package com.Lia.assistant.ui.screens.chat

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.Lia.assistant.data.ApiKeyStore
import com.Lia.assistant.data.ChatMessage
import com.Lia.assistant.data.ConversationRecord
import com.Lia.assistant.data.NovaAppState
import com.Lia.assistant.data.NovaOrbState
import com.Lia.assistant.forge.ForgeController
import com.Lia.assistant.forge.ForgeIntent
import com.Lia.assistant.ui.components.NovaEmptyState
import com.Lia.assistant.ui.components.NovaMessageBubble
import com.Lia.assistant.ui.components.NovaTopBar
import com.Lia.assistant.ui.components.NovaTypingDots
import com.Lia.assistant.ui.fx.LiaOrb3D
import com.Lia.assistant.ui.theme.LocalBottomBarInset
import com.Lia.assistant.ui.theme.LocalNovaColors
import com.Lia.assistant.ui.theme.LocalNovaReducedMotion
import com.Lia.assistant.ui.theme.NovaRadii
import com.Lia.assistant.ui.theme.NovaSpacing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.Lia.assistant.ui.theme.depthSurface
import com.Lia.assistant.ui.theme.nightSky
import com.Lia.assistant.ui.theme.rememberDeviceTilt
import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.voice.ChatPromptBuilder
import com.Lia.assistant.voice.ChatReplyResult
import com.Lia.assistant.voice.ChatTurn
import com.Lia.assistant.voice.GeminiTextClient
import com.Lia.assistant.voice.IdentityResponder
import com.Lia.assistant.voice.JoyaMood
import com.Lia.assistant.voice.JoyaMoodController
import com.Lia.assistant.voice.ZoyaGlowController
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChatScreen(
    appState: NovaAppState,
    onBack: () -> Unit,
    onOpenForge: () -> Unit,
    initialConversationId: String? = null,
    initialPrompt: String? = null,
    initialMode: String? = null
) {
    val context = LocalContext.current
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current
    val bottomBarInset = LocalBottomBarInset.current
    val haptics = LocalHapticFeedback.current
    val tilt by rememberDeviceTilt(enabled = !reducedMotion)
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val currentMood by JoyaMoodController.mood.collectAsStateWithLifecycle()

    val conversationId = remember(initialConversationId) {
        initialConversationId ?: UUID.randomUUID().toString()
    }
    val messages = remember(conversationId) {
        mutableStateListOf<ChatMessage>().apply {
            val existing = appState.conversations.firstOrNull { it.id == conversationId }
            if (existing != null) addAll(existing.messages)
        }
    }
    var inputText by remember(conversationId) { mutableStateOf("") }
    var isTyping by remember(conversationId) { mutableStateOf(false) }
    var activeReplyJob by remember(conversationId) { mutableStateOf<Job?>(null) }
    var promptDispatched by rememberSaveable(conversationId, initialPrompt) { mutableStateOf(false) }

    DisposableEffect(conversationId) {
        onDispose {
            activeReplyJob?.cancel()
            activeReplyJob = null
        }
    }

    // Create TextToSpeech safely once and shut down on dispose
    var ttsReady by remember { mutableStateOf(false) }
    val tts = remember(context) {
        runCatching {
            TextToSpeech(context.applicationContext) { status ->
                ttsReady = status == TextToSpeech.SUCCESS
            }
        }.getOrNull()
    }
    DisposableEffect(tts) {
        onDispose {
            runCatching {
                tts?.stop()
                tts?.shutdown()
            }
        }
    }

    fun persistConversation() {
        val existingTitle = appState.conversations.firstOrNull { it.id == conversationId }?.title
            ?.takeIf { it.isNotBlank() && it != "New chat" }
        val resolvedTitle = when {
            messages.firstOrNull()?.isUser == false && existingTitle != null -> existingTitle
            else -> messages.firstOrNull { it.isUser }?.text ?: existingTitle ?: "New chat"
        }
        val lastMsg = messages.lastOrNull()?.text.orEmpty()
        appState.applyUpsertConversation(
            ConversationRecord(
                id = conversationId,
                title = resolvedTitle.take(40),
                preview = lastMsg.take(72),
                updatedAtMs = System.currentTimeMillis(),
                mode = "CHAT",
                messages = messages.toList()
            )
        )
    }

    fun requestReply(ownerName: String) {
        val apiKey = ApiKeyStore.getKey(context)
        val memoryContext = com.Lia.assistant.core.LongTermMemoryStore.buildPromptContext(
            com.Lia.assistant.core.LongTermMemoryStore.load(context)
        )
        val basePrompt = ChatPromptBuilder.build(
            personality = appState.personality,
            language = appState.language,
            assistantName = appState.assistantName,
            userName = ownerName
        )
        val moodDirective = if (
            appState.personality == com.Lia.assistant.data.Personality.GF_MODE ||
            appState.personality == com.Lia.assistant.data.Personality.COMPANION ||
            currentMood != JoyaMood.HAPPY
        ) {
            JoyaMoodController.promptDirective(
                mood = JoyaMoodController.mood.value,
                assistantName = appState.assistantName,
                userName = ownerName
            )
        } else {
            ""
        }
        val systemPrompt = listOf(basePrompt, moodDirective, memoryContext)
            .filter { it.isNotBlank() }
            .joinToString("\n\n")
        val history = messages.filter { !it.isError && !it.isForgeLaunch }
            .map { ChatTurn(it.isUser, it.text) }

        isTyping = true
        activeReplyJob?.cancel()
        activeReplyJob = scope.launch {
            when (val result = GeminiTextClient.reply(apiKey, systemPrompt, history)) {
                is ChatReplyResult.Error -> {
                    messages.add(
                        ChatMessage(
                            text = result.message,
                            isUser = false,
                            isError = true
                        )
                    )
                    isTyping = false
                    persistConversation()
                }
                is ChatReplyResult.Success -> {
                    if (reducedMotion) {
                        messages.add(ChatMessage(text = result.text, isUser = false))
                    } else {
                        val words = result.text.split(Regex("\\s+")).filter { it.isNotEmpty() }
                        val streamingMsg = ChatMessage(text = "", isUser = false, isStreaming = true)
                        messages.add(streamingMsg)
                        val idx = messages.lastIndex
                        val builder = StringBuilder()
                        words.forEach { w ->
                            if (builder.isNotEmpty()) builder.append(' ')
                            builder.append(w)
                            if (idx in messages.indices) {
                                messages[idx] = streamingMsg.copy(text = builder.toString(), isStreaming = true)
                            }
                            delay(20L)
                        }
                        if (idx in messages.indices) {
                            messages[idx] = streamingMsg.copy(text = result.text, isStreaming = false)
                        }
                    }
                    isTyping = false
                    persistConversation()
                }
            }
        }
    }

    fun sendText(raw: String) {
        val text = raw.trim()
        if (text.isEmpty() || isTyping) return
        inputText = ""
        messages.add(ChatMessage(text = text, isUser = true))
        persistConversation()

        val ownerName = appState.userName.ifBlank { IdentityResponder.DEFAULT_OWNER_NAME }
        val nextMood = JoyaMoodController.onUserMessage(text)
        when (nextMood) {
            JoyaMood.PLAYFUL_POUT -> ZoyaGlowController.triggerAlert("instagram_dm", "थोड़ा नखरा", holdMs = 3_500L)
            JoyaMood.SOFT_SMILE -> ZoyaGlowController.triggerAlert("vip_contact", "मान गई", holdMs = 3_500L)
            JoyaMood.HAPPY -> ZoyaGlowController.triggerAlert("voice_transcription", "Listening", holdMs = 2_000L)
        }
        val localIdentityReply = IdentityResponder.matchLocalReply(text, ownerName)
        if (localIdentityReply != null) {
            messages.add(ChatMessage(text = localIdentityReply, isUser = false))
            persistConversation()
            return
        }

        val forgePrompt = ForgeIntent.extract(text)
        if (forgePrompt != null) {
            val startResult = ForgeController.start(context, forgePrompt, isEdit = false)
            messages.add(
                ChatMessage(
                    text = if (startResult == com.Lia.assistant.forge.ForgeStartResult.Started) {
                        "Opening the Forge to build your website..."
                    } else startResult.spokenSummary(),
                    isUser = false,
                    isForgeLaunch = startResult == com.Lia.assistant.forge.ForgeStartResult.Started
                )
            )
            persistConversation()
            if (startResult == com.Lia.assistant.forge.ForgeStartResult.Started) {
                onOpenForge()
            }
            return
        }

        requestReply(ownerName)
    }

    LaunchedEffect(initialPrompt, promptDispatched) {
        val pending = initialPrompt?.trim()
        if (!pending.isNullOrEmpty() && !promptDispatched) {
            promptDispatched = true
            sendText(pending)
        }
    }

    LaunchedEffect(messages.size, messages.lastOrNull()?.text?.length) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    val isWriteMode = initialMode.equals("write", ignoreCase = true)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nightSky(
                ambientTint = when {
                    isTyping -> colors.lagoon
                    currentMood == JoyaMood.PLAYFUL_POUT -> colors.lotus
                    currentMood == JoyaMood.SOFT_SMILE -> colors.accent
                    else -> colors.accent
                },
                tiltX = tilt.x,
                tiltY = tilt.y
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
            .padding(bottom = bottomBarInset)
    ) {
        NovaTopBar(
            title = if (isWriteMode) "Write with ${appState.assistantName}" else appState.assistantName,
            subtitle = when {
                isTyping -> "Typing..."
                currentMood == JoyaMood.PLAYFUL_POUT -> "${currentMood.badgeHindi} · मनाओ ना"
                currentMood == JoyaMood.SOFT_SMILE -> "${currentMood.badgeHindi} · खुश हूँ"
                isWriteMode -> "Notes, code, emails & shayari"
                else -> "Here to help"
            },
            onBack = onBack,
            leadingContent = {
                LiaOrb3D(
                    state = if (isTyping) NovaOrbState.THINKING else NovaOrbState.IDLE,
                    size = 40.dp,
                    amplitude = if (isTyping) 0.35f else 0.05f,
                    style = appState.orbStyle,
                    assistantName = appState.assistantName
                )
            }
        )

        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (messages.isEmpty()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = NovaSpacing.lg),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    NovaEmptyState(
                        icon = Icons.Default.AutoAwesome,
                        title = if (isWriteMode) "Notes, code & content" else "Say hello to ${appState.assistantName}",
                        subtitle = if (isWriteMode) {
                            "Choose a starter below or tell me what you want to write."
                        } else {
                            "हिंदी, Hinglish या English में पूछें — मैं आपकी दोस्त हूँ।"
                        }
                    )
                    if (isWriteMode) {
                        Spacer(Modifier.height(NovaSpacing.md))
                        val starters = listOf(
                            "नोट्स लिखो" to "आज के लिए छोटा स्टडी प्लान और नोट्स बना दो।",
                            "कोड लिखो" to "Python में एक आसान कैलकुलेटर का कोड लिखो और सरल हिंदी में समझाओ।",
                            "ईमेल लिखो" to "ऑफ़िस में एक दिन की छुट्टी के लिए छोटा और साफ़ ईमेल लिख दो।",
                            "शायरी" to "दोस्ती पर एक प्यारी सी छोटी हिंदी शायरी सुनाओ।"
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(NovaSpacing.sm),
                            verticalArrangement = Arrangement.spacedBy(NovaSpacing.sm)
                        ) {
                            starters.forEach { (label, prompt) ->
                                AssistChip(
                                    onClick = { sendText(prompt) },
                                    label = { Text(label, color = colors.textPrimary) },
                                    colors = AssistChipDefaults.assistChipColors(
                                        containerColor = colors.surfaceRaised
                                    ),
                                    border = BorderStroke(1.dp, colors.surfaceBorder)
                                )
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        horizontal = NovaSpacing.lg,
                        vertical = NovaSpacing.md
                    ),
                    verticalArrangement = Arrangement.spacedBy(NovaSpacing.md)
                ) {
                    items(messages, key = { it.id }) { msg ->
                        NovaMessageBubble(
                            message = msg,
                            onCopy = {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                cm?.setPrimaryClip(ClipData.newPlainText(appState.assistantName, msg.text))
                                Toast.makeText(context, "कॉपी हो गया", Toast.LENGTH_SHORT).show()
                            },
                            onSpeak = {
                                val engine = tts
                                if (ttsReady && engine != null) {
                                    runCatching {
                                        val hasDevanagari = msg.text.any { it in '\u0900'..'\u097F' }
                                        if (hasDevanagari || appState.language == LanguagePreference.HINDI) {
                                            val hindiLocale = Locale.forLanguageTag("hi-IN")
                                            val status = engine.isLanguageAvailable(hindiLocale)
                                            if (status >= TextToSpeech.LANG_AVAILABLE) {
                                                engine.language = hindiLocale
                                            }
                                        }
                                        engine.setSpeechRate(appState.speechSpeed.coerceIn(0.6f, 1.6f))
                                        engine.speak(msg.text, TextToSpeech.QUEUE_FLUSH, null, msg.id)
                                    }
                                }
                            },
                            onRetry = if (!msg.isUser && msg.id == messages.lastOrNull()?.id && messages.any { it.isUser }) {
                                {
                                    if (!isTyping && messages.any { it.isUser }) {
                                        val ownerName = appState.userName.ifBlank { IdentityResponder.DEFAULT_OWNER_NAME }
                                        while (messages.isNotEmpty() && !messages.last().isUser) {
                                            messages.removeAt(messages.lastIndex)
                                        }
                                        requestReply(ownerName)
                                    }
                                }
                            } else null,
                            onOpenForge = onOpenForge
                        )
                    }
                    if (isTyping && messages.lastOrNull()?.isStreaming != true) {
                        item {
                            NovaTypingDots(modifier = Modifier.padding(start = NovaSpacing.sm, top = NovaSpacing.xs))
                        }
                    }
                }
            }
        }

        // Floating glass input pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = NovaSpacing.lg, vertical = NovaSpacing.sm)
                .depthSurface(RoundedCornerShape(NovaRadii.pill), elevation = 8.dp)
                .clip(RoundedCornerShape(NovaRadii.pill))
                .background(colors.surfaceGlass)
                .border(BorderStroke(1.dp, colors.surfaceBorder), RoundedCornerShape(NovaRadii.pill))
                .padding(start = NovaSpacing.lg, end = NovaSpacing.xs, top = NovaSpacing.xs, bottom = NovaSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BasicTextField(
                value = inputText,
                onValueChange = { inputText = it },
                singleLine = false,
                maxLines = 4,
                cursorBrush = SolidColor(colors.accent),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.textPrimary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { sendText(inputText) }),
                decorationBox = { inner ->
                    Box(modifier = Modifier.padding(vertical = NovaSpacing.sm)) {
                        if (inputText.isEmpty()) {
                            Text(
                                text = "Message ${appState.assistantName}...",
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textTertiary
                            )
                        }
                        inner()
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("chat_input_field")
            )
            Spacer(Modifier.width(NovaSpacing.sm))
            val sendInteraction = remember { MutableInteractionSource() }
            val sendPressed by sendInteraction.collectIsPressedAsState()
            val sendEnabled = inputText.isNotBlank() && !isTyping
            val sendScale by animateFloatAsState(
                targetValue = if (sendPressed && sendEnabled && !reducedMotion) 0.96f else 1f,
                animationSpec = spring(stiffness = 600f, dampingRatio = 0.72f),
                label = "chatSendScale"
            )
            IconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    sendText(inputText)
                },
                enabled = sendEnabled,
                interactionSource = sendInteraction,
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = sendScale
                        scaleY = sendScale
                    }
                    .clip(CircleShape)
                    .background(if (sendEnabled) colors.accent else colors.surfaceRaised)
                    .testTag("chat_send_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send message",
                    tint = if (sendEnabled) colors.onAccent else colors.textTertiary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(Modifier.height(NovaSpacing.xs))
    }
}
