package com.Lia.assistant.voice

import com.Lia.assistant.data.ApiBudgetManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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

    /**
     * Ordered automatic failover chain for text, reasoning, coding, multimodal, and lightweight tasks.
     * When any model returns 404/429/5xx or times out, Joya automatically cools it down and jumps to the next model.
     */
    val TEXT_MODEL_CHAIN: List<String> = listOf(
        "gemini-helium",
        "gemini-4-hydrogen",
        "gemini-3.8-flash",
        "gemini-3.7-flash",
        "gemini-3.6-flash",
        "gemini-3.5-flash",
        "gemini-3.5-flash-lite",
        "gemini-3.1-flash-lite",
        "gemini-2.5-flash-lite",
        "gemini-3-flash-preview",
        "gemma-4-31b-it",
        "gemma-4-26b-a4b-it"
    )

    internal const val COOLDOWN_RETRYABLE_MS = 45_000L
    internal const val COOLDOWN_NON_RETRYABLE_MS = 300_000L
    private const val MAX_FAILOVER_PASSES = 2

    internal val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var cachedModel: String? = null

    @Volatile
    private var cachedDiscoveredModels: List<String>? = null

    private val modelCooldownUntilMs = java.util.concurrent.ConcurrentHashMap<String, Long>()

    fun clearModelCache() {
        cachedModel = null
        cachedDiscoveredModels = null
        modelCooldownUntilMs.clear()
    }

    internal fun isRetryableError(httpCode: Int, reason: String = ""): Boolean {
        if (httpCode in setOf(429, 500, 502, 503, 504)) return true
        val msg = reason.lowercase()
        return listOf(
            "429",
            "too many requests",
            "quota",
            "resource_exhausted",
            "rate limit",
            "unavailable",
            "deadline",
            "timeout"
        ).any { it in msg }
    }

    internal fun markModelCooldown(
        model: String,
        httpCode: Int,
        nowMs: Long = System.currentTimeMillis(),
        reason: String = ""
    ) {
        val duration = when {
            isRetryableError(httpCode, reason) -> COOLDOWN_RETRYABLE_MS
            httpCode == 400 || httpCode == 404 -> COOLDOWN_NON_RETRYABLE_MS
            else -> 0L
        }
        if (duration > 0L) {
            modelCooldownUntilMs[model] = nowMs + duration
        }
    }

    internal fun soonestCooldownWaitMs(
        models: List<String>,
        nowMs: Long = System.currentTimeMillis()
    ): Long {
        if (models.isEmpty()) return 0L
        if (models.any { !isModelCoolingDown(it, nowMs) }) return 0L
        val soonest = models.minOfOrNull { modelCooldownUntilMs[it] ?: nowMs } ?: nowMs
        return (soonest - nowMs).coerceIn(50L, 2_000L)
    }

    internal fun isModelCoolingDown(model: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val until = modelCooldownUntilMs[model] ?: return false
        if (nowMs >= until) {
            modelCooldownUntilMs.remove(model)
            return false
        }
        return true
    }

    internal fun buildFailoverChain(
        discoveredModels: List<String>,
        nowMs: Long = System.currentTimeMillis()
    ): List<String> {
        val ordered = LinkedHashSet<String>()
        val discoveredSet = discoveredModels.map { it.removePrefix("models/").trim() }.toSet()
        if (discoveredSet.isNotEmpty()) {
            // Prefer exact user-requested models that the API key actually exposes first.
            TEXT_MODEL_CHAIN.forEach { if (it in discoveredSet) ordered.add(it) }
            // Keep any extra generateContent flash models discovered from /models as tail fallbacks.
            discoveredModels
                .map { it.removePrefix("models/").trim() }
                .filter { name ->
                    val lower = name.lowercase()
                    name.isNotEmpty() &&
                        lower.contains("flash") &&
                        !lower.contains("live") &&
                        !lower.contains("image") &&
                        !lower.contains("tts")
                }
                .forEach { ordered.add(it) }
        }
        // Always include the full user-requested chain so failover works even if /models failed or cached stale.
        TEXT_MODEL_CHAIN.forEach { ordered.add(it) }

        val healthy = ordered.filterNot { isModelCoolingDown(it, nowMs) }
        return if (healthy.isNotEmpty()) healthy else ordered.toList()
    }

    internal fun extractDiscoveredModels(rawJson: String): List<String> {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
        val models = root.optJSONArray("models") ?: return emptyList()
        val result = mutableListOf<String>()
        for (i in 0 until models.length()) {
            val m = models.optJSONObject(i) ?: continue
            val name = m.optString("name").removePrefix("models/").trim()
            if (name.isEmpty()) continue
            val methods = m.optJSONArray("supportedGenerationMethods") ?: continue
            val supportsGenerate = (0 until methods.length()).any {
                methods.optString(it) == "generateContent"
            }
            if (supportsGenerate) {
                result.add(name)
            }
        }
        return result
    }

    private suspend fun discoverModelsIfNeeded(apiKey: String): List<String> = withContext(Dispatchers.IO) {
        cachedDiscoveredModels?.let { return@withContext it }
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) return@withContext emptyList()
        val request = Request.Builder()
            .url("$BASE_URL/models")
            .header("x-goog-api-key", cleanKey)
            .get()
            .build()
        runCatching {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList()
                val bodyStr = response.body?.string().orEmpty()
                val discovered = extractDiscoveredModels(bodyStr)
                if (discovered.isNotEmpty()) {
                    cachedDiscoveredModels = discovered
                }
                discovered
            }
        }.getOrDefault(emptyList())
    }

    internal suspend fun resolveModel(apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        val cached = cachedModel
        if (cached != null && !isModelCoolingDown(cached)) {
            return@withContext Result.success(cached)
        }
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Gemini API key is missing."))
        }
        val discovered = discoverModelsIfNeeded(cleanKey)
        val chosen = buildFailoverChain(discovered).firstOrNull()
            ?: return@withContext Result.failure(
                IOException("No compatible Gemini generateContent model was found.")
            )
        cachedModel = chosen
        Result.success(chosen)
    }

    internal fun pickBestModelFromListJson(rawJson: String): String? {
        val discovered = extractDiscoveredModels(rawJson)
        if (discovered.isEmpty()) return null
        val discoveredSet = discovered.toSet()
        TEXT_MODEL_CHAIN.firstOrNull { it in discoveredSet }?.let { return it }
        return discovered.firstOrNull { name ->
            val lower = name.lowercase()
            lower.contains("flash") &&
                !lower.contains("live") &&
                !lower.contains("image") &&
                !lower.contains("tts")
        } ?: discovered.firstOrNull()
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
            val discovered = discoverModelsIfNeeded(candidateKey)
            val allCandidates = buildFailoverChain(discovered)
            var keyInvalid = false
            var sawQuotaOrServerError = false

            for (pass in 0 until MAX_FAILOVER_PASSES) {
                val nowMs = System.currentTimeMillis()
                val candidates = allCandidates.filterNot { isModelCoolingDown(it, nowMs) }
                if (candidates.isEmpty()) {
                    val waitMs = soonestCooldownWaitMs(allCandidates, nowMs)
                    if (waitMs > 0L) delay(waitMs)
                    continue
                }

                for (model in candidates) {
                    val payload = JSONObject()
                        .put("contents", contents)
                        .apply {
                            // Gemma instruction-tuned models may also accept systemInstruction on v1beta;
                            // include it cleanly for all Gemini & Gemma models.
                            if (systemInstruction.isNotBlank()) {
                                put(
                                    "systemInstruction",
                                    JSONObject().put(
                                        "parts",
                                        JSONArray().put(JSONObject().put("text", systemInstruction))
                                    )
                                )
                            }
                        }

                    val request = Request.Builder()
                        .url("$BASE_URL/models/$model:generateContent")
                        .header("x-goog-api-key", candidateKey)
                        .post(payload.toString().toRequestBody(JSON_MEDIA))
                        .build()

                    try {
                        httpClient.newCall(request).execute().use { response ->
                            val bodyStr = response.body?.string().orEmpty()
                            if (!response.isSuccessful) {
                                val code = response.code
                                val reason = parseApiErrorReason(bodyStr)
                                if (code == 401 || code == 403) {
                                    ApiBudgetManager.markKeyError(candidateKey, code)
                                    lastError = "Invalid Gemini API key (HTTP $code)."
                                    keyInvalid = true
                                    return@use
                                }
                                if (isRetryableError(code, reason) || code == 400 || code == 404) {
                                    markModelCooldown(model, code, reason = reason)
                                    if (isRetryableError(code, reason)) {
                                        sawQuotaOrServerError = true
                                    }
                                    lastError = when (code) {
                                        404, 400 -> "Model $model unavailable — trying next model."
                                        429 -> "Rate limit on $model — switching to backup model."
                                        else -> "Gemini busy on $model (HTTP $code) — switching to backup model."
                                    }
                                    // Move on to next model immediately.
                                    return@use
                                }
                                markModelCooldown(model, 400, reason = reason)
                                lastError = "Gemini error ($model, HTTP $code): $reason"
                                return@use
                            }
                            val text = extractReplyText(bodyStr)
                            if (text.isNullOrBlank()) {
                                markModelCooldown(model, 503, reason = "empty reply")
                                lastError = "Empty or filtered reply from $model — trying next model."
                                return@use
                            }
                            val trimmed = text.trim()
                            cachedModel = model
                            if (canUseCache) {
                                ApiBudgetManager.putCachedReply(lastUserPrompt, trimmed, model)
                            }
                            return@withContext ChatReplyResult.Success(trimmed, model)
                        }
                    } catch (err: IOException) {
                        markModelCooldown(model, 503, reason = err.message.orEmpty())
                        sawQuotaOrServerError = true
                        lastError = "Couldn't reach $model — trying backup model."
                    }
                    if (keyInvalid) break
                }

                if (keyInvalid) break
                if (pass + 1 < MAX_FAILOVER_PASSES) {
                    delay(250L)
                }
            }

            if (sawQuotaOrServerError && !keyInvalid) {
                ApiBudgetManager.markKeyError(candidateKey, 429)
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
