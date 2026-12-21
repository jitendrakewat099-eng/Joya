package com.Lia.assistant.forge

import com.Lia.assistant.voice.GeminiTextClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

sealed class ForgeStreamEvent {
    data class Chunk(val text: String, val accumulatedLength: Int) : ForgeStreamEvent()
    data class Finished(val fullHtml: String, val finishReason: String?) : ForgeStreamEvent()
    data class Retrying(val reason: String) : ForgeStreamEvent()
    data class Failed(val message: String) : ForgeStreamEvent()
}

object WebsiteForgeClient {
    private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
    private const val MIN_COMPLETE_CHARS = 1_500
    private const val ACCEPT_TRUNCATED_CHARS = 14_000
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    private val streamClient = GeminiTextClient.httpClient.newBuilder()
        .readTimeout(180, TimeUnit.SECONDS)
        .connectTimeout(25, TimeUnit.SECONDS)
        .build()

    fun mapErrorMessage(raw: String): String {
        val lower = raw.lowercase()
        return when {
            lower.contains("503") || lower.contains("unavailable") || lower.contains("overloaded") ->
                "Gemini is temporarily busy. Please tap Retry in a moment."
            lower.contains("401") || lower.contains("403") || lower.contains("api key") ->
                "Invalid Gemini API key. Check your key in Settings."
            lower.contains("429") || lower.contains("quota") ->
                "Rate limit reached. Wait a few seconds and try again."
            else -> raw.ifBlank { "Couldn't generate the website. Please retry." }
        }
    }

    fun streamWebsite(
        apiKey: String,
        systemPrompt: String,
        retryHint: String? = null
    ): Flow<ForgeStreamEvent> = flow {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            emit(ForgeStreamEvent.Failed("Add your Gemini API key in Settings first."))
            return@flow
        }

        val model = GeminiTextClient.resolveModel(cleanKey).getOrElse { err ->
            emit(ForgeStreamEvent.Failed(mapErrorMessage(err.message.orEmpty())))
            return@flow
        }

        var retriedOverload = false
        var retriedShort = false
        var currentPrompt = systemPrompt

        while (coroutineContext.isActive) {
            val result = executeSingleStream(
                apiKey = cleanKey,
                model = model,
                prompt = currentPrompt,
                onChunk = { chunk, totalLen ->
                    emit(ForgeStreamEvent.Chunk(chunk, totalLen))
                }
            )

            when (result) {
                is StreamOutcome.Error -> {
                    val overloaded = result.httpCode == 503 ||
                        result.message.contains("UNAVAILABLE", ignoreCase = true) ||
                        result.message.contains("overloaded", ignoreCase = true)
                    if (overloaded && !retriedOverload) {
                        retriedOverload = true
                        emit(ForgeStreamEvent.Retrying("Gemini is busy — retrying in 4s..."))
                        delay(4_000L)
                        continue
                    }
                    emit(ForgeStreamEvent.Failed(mapErrorMessage(result.message)))
                    return@flow
                }

                is StreamOutcome.Success -> {
                    val cleaned = ForgeHtml.stripFences(result.rawText)
                    val complete = ForgeHtml.isComplete(cleaned)
                    if (complete && cleaned.length >= MIN_COMPLETE_CHARS && ForgeHtml.looksLikeHtml(cleaned)) {
                        emit(ForgeStreamEvent.Finished(ForgeHtml.withSafetyNet(cleaned), result.finishReason))
                        return@flow
                    }
                    if (!complete && cleaned.length >= ACCEPT_TRUNCATED_CHARS && ForgeHtml.looksLikeHtml(cleaned)) {
                        val repaired = ForgeHtml.withSafetyNet(ForgeHtml.repairTruncated(cleaned))
                        emit(ForgeStreamEvent.Finished(repaired, result.finishReason))
                        return@flow
                    }
                    if (!retriedShort) {
                        retriedShort = true
                        val hint = retryHint
                            ?: "Write completely original markup, copy and code; finish the whole page ending with </html>."
                        currentPrompt = "$systemPrompt\n\nIMPORTANT: $hint"
                        emit(ForgeStreamEvent.Retrying("Refining and completing the full page..."))
                        continue
                    }
                    emit(ForgeStreamEvent.Failed("Gemini stopped before finishing the page. Tap Retry."))
                    return@flow
                }
            }
        }
    }.flowOn(Dispatchers.IO)

    private sealed class StreamOutcome {
        data class Success(val rawText: String, val finishReason: String?) : StreamOutcome()
        data class Error(val message: String, val httpCode: Int? = null) : StreamOutcome()
    }

    private suspend fun executeSingleStream(
        apiKey: String,
        model: String,
        prompt: String,
        onChunk: suspend (String, Int) -> Unit
    ): StreamOutcome {
        val genConfig = JSONObject()
        if (model.contains("2.5")) {
            genConfig.put("thinkingConfig", JSONObject().put("thinkingBudget", 0))
        }

        val payload = JSONObject()
            .put(
                "contents",
                JSONArray().put(
                    JSONObject()
                        .put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                )
            )
        if (genConfig.length() > 0) {
            payload.put("generationConfig", genConfig)
        }

        val request = Request.Builder()
            .url("$BASE_URL/models/$model:streamGenerateContent?alt=sse")
            .header("x-goog-api-key", apiKey)
            .header("Accept", "text/event-stream")
            .post(payload.toString().toRequestBody(JSON_MEDIA))
            .build()

        val call = streamClient.newCall(request)
        val buffer = StringBuilder()
        var finishReason: String? = null

        return try {
            call.execute().use { response ->
                if (!response.isSuccessful) {
                    val bodyStr = response.body?.string().orEmpty()
                    val reason = GeminiTextClient.parseApiErrorReason(bodyStr)
                    return StreamOutcome.Error(
                        message = "HTTP ${response.code}: $reason",
                        httpCode = response.code
                    )
                }
                val source = response.body?.source()
                    ?: return StreamOutcome.Error("Empty response stream from Gemini.")
                while (!source.exhausted()) {
                    if (!coroutineContext.isActive) {
                        call.cancel()
                        return StreamOutcome.Error("Cancelled")
                    }
                    val line = source.readUtf8Line() ?: break
                    val data = SseParser.extractDataPayload(line) ?: continue
                    val err = SseParser.extractError(data)
                    if (err != null) {
                        return StreamOutcome.Error(err)
                    }
                    val fr = SseParser.extractFinishReason(data)
                    if (fr != null) finishReason = fr
                    val chunk = SseParser.extractText(data)
                    if (chunk.isNotEmpty()) {
                        buffer.append(chunk)
                        onChunk(chunk, buffer.length)
                    }
                }
                StreamOutcome.Success(buffer.toString(), finishReason)
            }
        } catch (e: IOException) {
            if (!coroutineContext.isActive) {
                StreamOutcome.Error("Cancelled")
            } else {
                StreamOutcome.Error("Couldn't reach Gemini. Check your connection and retry.")
            }
        }
    }
}
