package com.Lia.assistant.voice

import android.util.Log
import com.Lia.assistant.data.AppCheckState
import com.Lia.assistant.forge.ForgeStreamEvent
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

/**
 * Server-side Gemini client powered by Firebase AI Logic + App Check.
 * Keeps Gemini credentials strictly on the server — zero API key is stored or sent from the device.
 */
object FirebaseAiChatClient {
    private const val TAG = "FirebaseAiChat"
    private const val PRIMARY_MODEL = "gemini-4-hydrogen"
    private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
    private const val PRIMARY_TIMEOUT_MS = 25_000L
    private const val FALLBACK_TIMEOUT_MS = 35_000L
    private const val FORGE_PRIMARY_TIMEOUT_MS = 90_000L
    private const val FORGE_FALLBACK_TIMEOUT_MS = 90_000L

    private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
    private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
    private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
        "unavailable",
        "overloaded",
        "high demand",
        "resource exhausted",
        "resource_exhausted",
        "quota",
        "rate limit",
        "too many requests",
        "deadline exceeded"
    )

    fun isAvailable(): Boolean = AppCheckState.isReady

    private fun buildModel(
        modelName: String,
        level: ThinkingLevel,
        systemInstruction: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        },
        systemInstruction = systemInstruction.takeIf { it.isNotBlank() }?.let { sys ->
            content { text(sys) }
        }
    )

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        systemInstruction: String,
        primaryTimeoutMs: Long = PRIMARY_TIMEOUT_MS,
        fallbackTimeoutMs: Long = FALLBACK_TIMEOUT_MS,
        block: suspend (GenerativeModel, String) -> T
    ): T {
        val primary = buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, systemInstruction)
        try {
            return withTimeout(primaryTimeoutMs) { block(primary, PRIMARY_MODEL) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary server model ($PRIMARY_MODEL) timed out; switching to fallback", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary server model ($PRIMARY_MODEL) transient error; switching to fallback", e)
        }
        val fallback = buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, systemInstruction)
        return withTimeout(fallbackTimeoutMs) { block(fallback, FALLBACK_MODEL) }
    }

    suspend fun reply(
        systemInstruction: String,
        history: List<ChatTurn>
    ): ChatReplyResult {
        if (history.isEmpty()) {
            return ChatReplyResult.Error("Type a message first.")
        }
        val cleanTurns = history.filter { it.text.isNotBlank() }
        if (cleanTurns.isEmpty()) {
            return ChatReplyResult.Error("Type a message first.")
        }

        // Split prior turns into normalized alternating Content history + final user message
        val lastTurn = cleanTurns.last()
        val prior = if (lastTurn.isUser) cleanTurns.dropLast(1) else cleanTurns
        val promptText = if (lastTurn.isUser) lastTurn.text.trim() else "Continue."

        val sdkHistory = buildList<Content> {
            var lastRole: String? = null
            var buffer = StringBuilder()
            fun flush() {
                if (lastRole != null && buffer.isNotEmpty()) {
                    add(content(lastRole!!) { text(buffer.toString()) })
                }
            }
            for (turn in prior) {
                val role = if (turn.isUser) "user" else "model"
                if (lastRole == null && role != "user") continue
                if (role == lastRole) {
                    buffer.append("\n\n").append(turn.text.trim())
                } else {
                    flush()
                    lastRole = role
                    buffer = StringBuilder(turn.text.trim())
                }
            }
            flush()
        }

        return try {
            val (text, modelName) = runWithFallback(systemInstruction) { model, name ->
                val chat = model.startChat(history = sdkHistory)
                val acc = StringBuilder()
                chat.sendMessageStream(promptText).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) acc.append(delta)
                }
                acc.toString().trim() to name
            }
            if (text.isBlank()) {
                ChatReplyResult.Error("Server AI returned an empty response. Please try again.")
            } else {
                ChatReplyResult.Success(text, "$modelName (server)")
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Server AI timed out after fallback", e)
            ChatReplyResult.Error("Generation timed out. Please try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI Logic request failed", e)
            ChatReplyResult.Error(e.localizedMessage ?: "Server AI request failed.")
        }
    }

    fun streamWebsite(systemPrompt: String): Flow<ForgeStreamEvent> = flow {
        try {
            val acc = StringBuilder()
            val primary = buildModel(PRIMARY_MODEL, ThinkingLevel.LOW, "")
            try {
                withTimeout(FORGE_PRIMARY_TIMEOUT_MS) {
                    primary.generateContentStream(systemPrompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            acc.append(delta)
                            emit(ForgeStreamEvent.Chunk(delta, acc.length))
                        }
                    }
                }
            } catch (e: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                emit(ForgeStreamEvent.Retrying("Switching to faster server model..."))
                acc.clear()
                val fallback = buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, "")
                withTimeout(FORGE_FALLBACK_TIMEOUT_MS) {
                    fallback.generateContentStream(systemPrompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            acc.append(delta)
                            emit(ForgeStreamEvent.Chunk(delta, acc.length))
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!isTransientFailure(e)) throw e
                emit(ForgeStreamEvent.Retrying("Server busy, switching to backup model..."))
                acc.clear()
                val fallback = buildModel(FALLBACK_MODEL, ThinkingLevel.MINIMAL, "")
                withTimeout(FORGE_FALLBACK_TIMEOUT_MS) {
                    fallback.generateContentStream(systemPrompt).collect { chunk ->
                        val delta = chunk.text
                        if (!delta.isNullOrEmpty()) {
                            acc.append(delta)
                            emit(ForgeStreamEvent.Chunk(delta, acc.length))
                        }
                    }
                }
            }
            val fullHtml = acc.toString()
            if (fullHtml.isBlank()) {
                emit(ForgeStreamEvent.Failed("Server AI returned empty output. Please retry."))
            } else {
                emit(ForgeStreamEvent.Finished(fullHtml, "STOP"))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI Forge stream failed", e)
            emit(ForgeStreamEvent.Failed(e.localizedMessage ?: "Couldn't generate the website."))
        }
    }
}
