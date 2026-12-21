package com.Lia.assistant.ui.screens.chat

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.speech.tts.TextToSpeech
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
import com.Lia.assistant.ui.theme.depthSurface
import com.Lia.assistant.ui.theme.nightSky
import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.voice.ChatPromptBuilder
import com.Lia.assistant.voice.ChatReplyResult
import com.Lia.assistant.voice.ChatTurn
import com.Lia.assistant.voice.GeminiTextClient
import com.Lia.assistant.voice.IdentityResponder
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

@Composable
fun ChatScreen(
    appState: NovaAppState,
    onBack: () -> Unit,
    onOpenForge: () -> Unit,
    initialConversationId: String? = null
) {
    val context = LocalContext.current
    val colors = LocalNovaColors.current
    val reducedMotion = LocalNovaReducedMotion.current
    val bottomBarInset = LocalBottomBarInset.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    val conversationId = remember(initialConversationId) {
        initialConversationId ?: UUID.randomUUID().toString()
    }
    val messages = remember(conversationId) {
        mutableStateListOf<ChatMessage>().apply {
            val existing = appState.conversations.firstOrNull { it.id == conversationId }
            if (existing != null) addAll(existing.messages)
        }
    }
    var inputText by remember { mutableStateOf("") }
    var isTyping by remember { mutableStateOf(false) }

    // Create TextToSpeech once and shut down on dispose
    var ttsReady by remember { mutableStateOf(false) }
    val tts = remember(context) {
        var instance: TextToSpeech? = null
        instance = TextToSpeech(context.applicationContext) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
        }
        instance
    }
    DisposableEffect(tts) {
        onDispose {
            runCatching {
                tts.stop()
                tts.shutdown()
            }
        }
    }

    fun persistConversation() {
        val firstUser = messages.firstOrNull { it.isUser }?.text ?: "New chat"
        val lastMsg = messages.lastOrNull()?.text.orEmpty()
        appState.applyUpsertConversation(
            ConversationRecord(
                id = conversationId,
                title = firstUser.take(40),
                preview = lastMsg.take(72),
                updatedAtMs = System.currentTimeMillis(),
                mode = "CHAT",
                messages = messages.toList()
            )
        )
    }

    fun sendText(raw: String) {
        val text = raw.trim()
        if (text.isEmpty() || isTyping) return
        inputText = ""
        messages.add(ChatMessage(text = text, isUser = true))
        persistConversation()

        val ownerName = appState.userName.ifBlank { IdentityResponder.DEFAULT_OWNER_NAME }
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

        val apiKey = ApiKeyStore.getKey(context)
        val systemPrompt = ChatPromptBuilder.build(
            personality = appState.personality,
            language = appState.language,
            assistantName = appState.assistantName,
            userName = ownerName
        )
        val history = messages.filter { !it.isError && !it.isForgeLaunch }
            .map { ChatTurn(it.isUser, it.text) }

        isTyping = true
        scope.launch {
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

    LaunchedEffect(messages.size, messages.lastOrNull()?.text?.length) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .nightSky(ambientTint = if (isTyping) colors.lagoon else colors.accent)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
            .padding(bottom = bottomBarInset)
    ) {
        NovaTopBar(
            title = appState.assistantName,
            subtitle = if (isTyping) "Typing..." else "Here to help",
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
                NovaEmptyState(
                    icon = Icons.Default.AutoAwesome,
                    title = "Say hello to ${appState.assistantName}",
                    subtitle = "Type in Hindi, Hinglish, or English — or ask me to build a website.",
                    modifier = Modifier.align(Alignment.Center)
                )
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
                            },
                            onSpeak = {
                                if (ttsReady) {
                                    runCatching {
                                        val hasDevanagari = msg.text.any { it in '\u0900'..'\u097F' }
                                        if (hasDevanagari || appState.language == LanguagePreference.HINDI) {
                                            val hindiLocale = Locale.forLanguageTag("hi-IN")
                                            val status = tts.isLanguageAvailable(hindiLocale)
                                            if (status >= TextToSpeech.LANG_AVAILABLE) {
                                                tts.language = hindiLocale
                                            }
                                        }
                                        tts.setSpeechRate(appState.speechSpeed.coerceIn(0.6f, 1.6f))
                                        tts.speak(msg.text, TextToSpeech.QUEUE_FLUSH, null, msg.id)
                                    }
                                }
                            },
                            onRetry = {
                                val prevUser = messages.lastOrNull { it.isUser }?.text
                                if (!prevUser.isNullOrBlank()) sendText(prevUser)
                            },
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
            IconButton(
                onClick = { sendText(inputText) },
                enabled = inputText.isNotBlank() && !isTyping,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (inputText.isNotBlank() && !isTyping) colors.accent else colors.surfaceRaised)
                    .testTag("chat_send_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send message",
                    tint = if (inputText.isNotBlank() && !isTyping) colors.onAccent else colors.textTertiary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        Spacer(Modifier.height(NovaSpacing.xs))
    }
}
