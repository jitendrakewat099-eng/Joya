package com.Lia.assistant.voice

import com.Lia.assistant.data.ApiBudgetManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class ChatTurn(val isUser: Boolean, val text: String)

sealed class ChatReplyResult {
    data class Success(val text: String, val model: String) : ChatReplyResult()
    data class Error(val message: String) : ChatReplyResult()
}

object GeminiTextClient {
    private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()

    internal val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var cachedModel: String? = null

    fun clearModelCache() {
        cachedModel = null
    }

    internal suspend fun resolveModel(apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        cachedModel?.let { return@withContext Result.success(it) }
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Gemini API key is missing."))
        }
        val request = Request.Builder()
            .url("$BASE_URL/models")
            .header("x-goog-api-key", cleanKey)
            .get()
            .build()

        try {
            httpClient.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val reason = parseApiErrorReason(bodyStr)
                    return@withContext Result.failure(
                        IOException("HTTP ${response.code}: $reason")
                    )
                }
                val chosen = pickBestModelFromListJson(bodyStr)
                    ?: return@withContext Result.failure(
                        IOException("No compatible Gemini generateContent model was found.")
                    )
                cachedModel = chosen
                Result.success(chosen)
            }
        } catch (e: IOException) {
            Result.failure(IOException("Couldn't reach Gemini. Check your internet connection."))
        }
    }

    internal fun pickBestModelFromListJson(rawJson: String): String? {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null
        val models = root.optJSONArray("models") ?: return null
        var fallback: String? = null
        for (i in 0 until models.length()) {
            val m = models.optJSONObject(i) ?: continue
            val name = m.optString("name").removePrefix("models/").trim()
            if (name.isEmpty()) continue
            val methods = m.optJSONArray("supportedGenerationMethods") ?: continue
            val supportsGenerate = (0 until methods.length()).any {
                methods.optString(it) == "generateContent"
            }
            if (!supportsGenerate) continue
            if (fallback == null) fallback = name
            val lower = name.lowercase()
            if (lower.contains("flash") &&
                !lower.contains("live") &&
                !lower.contains("image") &&
                !lower.contains("tts")
            ) {
                return name
            }
        }
        return fallback
    }

    suspend fun reply(
        apiKey: String,
        systemInstruction: String,
        history: List<ChatTurn>
    ): ChatReplyResult = withContext(Dispatchers.IO) {
        val healthyKeys = ApiBudgetManager.selectHealthyKeys(apiKey)
        if (healthyKeys.isEmpty()) {
            return@withContext ChatReplyResult.Error("Add your Gemini API key in Settings first.")
        }
        if (history.isEmpty()) {
            return@withContext ChatReplyResult.Error("Type a message first.")
        }

        val lastUserPrompt = history.lastOrNull { it.isUser }?.text?.trim().orEmpty()
        val canUseCache = history.count { it.isUser } == 1 || ApiBudgetManager.tokenize(lastUserPrompt).size >= 4
        if (canUseCache) {
            ApiBudgetManager.getCachedReply(lastUserPrompt)?.let { (cachedText, cachedModel) ->
                return@withContext ChatReplyResult.Success(cachedText, cachedModel)
            }
        }

        val contents = normalizeContents(history)
        if (contents.length() == 0) {
            return@withContext ChatReplyResult.Error("Type a message first.")
        }

        var lastError = "Couldn't reach Gemini. Check your connection and try again."
        for (candidateKey in healthyKeys) {
            val model = resolveModel(candidateKey).getOrElse { err ->
                lastError = err.message ?: lastError
                continue
            }

            val payload = JSONObject()
                .put(
                    "systemInstruction",
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", systemInstruction))
                    )
                )
                .put("contents", contents)

            val request = Request.Builder()
                .url("$BASE_URL/models/$model:generateContent")
                .header("x-goog-api-key", candidateKey)
                .post(payload.toString().toRequestBody(JSON_MEDIA))
                .build()

            try {
                httpClient.newCall(request).execute().use { response ->
                    val bodyStr = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        ApiBudgetManager.markKeyError(candidateKey, response.code)
                        val reason = parseApiErrorReason(bodyStr)
                        lastError = when (response.code) {
                            401, 403 -> "Invalid Gemini API key (HTTP ${response.code})."
                            429 -> "Rate limit reached. Trying next key or retry shortly."
                            503 -> "Gemini is busy right now. Try again shortly."
                            else -> "Gemini error (HTTP ${response.code}): $reason"
                        }
                        if (response.code == 429 || response.code in 500..599) {
                            return@use
                        }
                        return@withContext ChatReplyResult.Error(lastError)
                    }
                    val text = extractReplyText(bodyStr)
                    if (text.isNullOrBlank()) {
                        return@withContext ChatReplyResult.Error("Gemini returned an empty or filtered reply.")
                    }
                    val trimmed = text.trim()
                    if (canUseCache) {
                        ApiBudgetManager.putCachedReply(lastUserPrompt, trimmed, model)
                    }
                    return@withContext ChatReplyResult.Success(trimmed, model)
                }
            } catch (_: IOException) {
                lastError = "Couldn't reach Gemini. Check your connection and try again."
            }
        }
        ChatReplyResult.Error(lastError)
    }

    internal fun extractReplyText(rawJson: String): String? {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null
        val candidates = root.optJSONArray("candidates") ?: return null
        val first = candidates.optJSONObject(0) ?: return null
        val parts = first.optJSONObject("content")?.optJSONArray("parts") ?: return null
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val t = parts.optJSONObject(i)?.optString("text").orEmpty()
            if (t.isNotEmpty()) sb.append(t)
        }
        return sb.toString().takeIf { it.isNotBlank() }
    }

    internal fun normalizeContents(history: List<ChatTurn>): JSONArray {
        val merged = mutableListOf<Pair<String, StringBuilder>>()
        val leadingModel = StringBuilder()
        var seenUser = false
        for (turn in history) {
            val clean = turn.text.trim()
            if (clean.isEmpty()) continue
            if (!seenUser && !turn.isUser) {
                if (leadingModel.isNotEmpty()) leadingModel.append("\n\n")
                leadingModel.append(clean)
                continue
            }
            seenUser = true
            val role = if (turn.isUser) "user" else "model"
            if (merged.isEmpty()) {
                val sb = StringBuilder()
                if (leadingModel.isNotEmpty()) {
                    sb.append("Context saved in chat:\n").append(leadingModel).append("\n\n")
                    leadingModel.clear()
                }
                sb.append(clean)
                merged.add(role to sb)
            } else if (merged.last().first == role) {
                merged.last().second.append("\n\n").append(clean)
            } else {
                merged.add(role to StringBuilder(clean))
            }
        }
        if (merged.isEmpty() && leadingModel.isNotEmpty()) {
            merged.add("user" to StringBuilder("Context saved in chat:\n").append(leadingModel))
        }
        return JSONArray().apply {
            merged.forEach { (role, text) ->
                put(
                    JSONObject()
                        .put("role", role)
                        .put("parts", JSONArray().put(JSONObject().put("text", text.toString())))
                )
            }
        }
    }

    internal fun parseApiErrorReason(rawJson: String): String {
        val err = runCatching { JSONObject(rawJson).optJSONObject("error") }.getOrNull()
        return err?.optString("message")?.take(140)?.ifBlank { null }
            ?: err?.optString("status")?.ifBlank { null }
            ?: "Unknown error"
    }
}
