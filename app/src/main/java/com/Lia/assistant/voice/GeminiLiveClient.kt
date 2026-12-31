package com.Lia.assistant.voice

import android.util.Base64
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class GeminiLiveClient(
    private val apiKey: String,
    private val listener: Listener,
    val model: String = MODEL
) {
    companion object {
        const val MODEL = "models/gemini-live-1"
        val LIVE_MODEL_CHAIN: List<String> = listOf(
            "models/gemini-live-1",
            "models/gemini-live-duplex-1",
            "models/gemini-4-live",
            "models/gemini-2.5-flash-native-audio-preview-12-2025",
            "models/gemini-3.1-flash-live-preview"
        )
        internal const val LIVE_COOLDOWN_RETRYABLE_MS = 45_000L
        internal const val LIVE_COOLDOWN_UNAVAILABLE_MS = 300_000L
        private val liveCooldownUntilMs = java.util.concurrent.ConcurrentHashMap<String, Long>()

        fun clearLiveCooldowns() {
            liveCooldownUntilMs.clear()
        }

        internal fun isRetryableLiveError(code: Int, reason: String): Boolean {
            if (code in setOf(429, 500, 502, 503, 504)) return true
            val msg = reason.lowercase()
            return listOf(
                "429",
                "too many requests",
                "quota",
                "resource_exhausted",
                "rate limit",
                "unavailable",
                "deadline",
                "timeout",
                "interrupted"
            ).any { it in msg }
        }

        internal fun markLiveModelCooldown(
            model: String,
            code: Int,
            reason: String,
            nowMs: Long = System.currentTimeMillis()
        ) {
            val clean = model.trim()
            if (clean.isEmpty()) return
            val duration = if (isRetryableLiveError(code, reason)) {
                LIVE_COOLDOWN_RETRYABLE_MS
            } else {
                LIVE_COOLDOWN_UNAVAILABLE_MS
            }
            liveCooldownUntilMs[clean] = nowMs + duration
        }

        internal fun isLiveModelCoolingDown(
            model: String,
            nowMs: Long = System.currentTimeMillis()
        ): Boolean {
            val until = liveCooldownUntilMs[model] ?: return false
            if (nowMs >= until) {
                liveCooldownUntilMs.remove(model)
                return false
            }
            return true
        }

        /**
         * Returns the next healthy live model index in priority order, starting after [currentIndex].
         * If every live model is cooling down, picks the one whose cooldown expires soonest so 24/7 voice never stalls.
         */
        internal fun selectNextLiveModelIndex(
            currentIndex: Int,
            nowMs: Long = System.currentTimeMillis()
        ): Int {
            val size = LIVE_MODEL_CHAIN.size
            if (size == 0) return 0
            for (offset in 1..size) {
                val idx = (currentIndex + offset) % size
                if (!isLiveModelCoolingDown(LIVE_MODEL_CHAIN[idx], nowMs)) {
                    return idx
                }
            }
            var bestIdx = (currentIndex + 1) % size
            var soonest = Long.MAX_VALUE
            for (i in LIVE_MODEL_CHAIN.indices) {
                val until = liveCooldownUntilMs[LIVE_MODEL_CHAIN[i]] ?: 0L
                if (until < soonest) {
                    soonest = until
                    bestIdx = i
                }
            }
            return bestIdx
        }

        internal fun soonestLiveCooldownWaitMs(nowMs: Long = System.currentTimeMillis()): Long {
            if (LIVE_MODEL_CHAIN.any { !isLiveModelCoolingDown(it, nowMs) }) return 0L
            val soonest = LIVE_MODEL_CHAIN.minOfOrNull { liveCooldownUntilMs[it] ?: nowMs } ?: nowMs
            return (soonest - nowMs).coerceIn(50L, 2_000L)
        }

        private const val WS_BASE =
            "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
        const val AUDIO_MIME_TYPE = "audio/pcm;rate=16000"

        private val fastClient: OkHttpClient = OkHttpClient.Builder()
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .writeTimeout(5, TimeUnit.SECONDS)
            .connectTimeout(8, TimeUnit.SECONDS)
            .pingInterval(6, TimeUnit.SECONDS)
            .build()

        // More patient profile for 1-2 bar slow mobile networks so handshakes & replies aren't dropped prematurely.
        private val slowClient: OkHttpClient = OkHttpClient.Builder()
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .connectTimeout(20, TimeUnit.SECONDS)
            .pingInterval(15, TimeUnit.SECONDS)
            .build()
    }

    interface Listener {
        fun onSetupComplete()
        fun onAudioChunk(bytes: ByteArray)
        fun onInputTranscript(text: String)
        fun onOutputTranscript(text: String)
        fun onToolCall(id: String, name: String, args: JSONObject)
        fun onTurnComplete()
        fun onInterrupted()
        fun onError(message: String)
        fun onClosed()
        fun onGoAway() {}
        fun onSessionResumptionHandle(handle: String) {}
        fun onSetupRejected(code: Int, reason: String) {
            onError(reason)
        }
    }

    private val deduplicator = ToolCallDeduplicator()

    @Volatile
    private var webSocket: WebSocket? = null

    @Volatile
    private var closedByClient = false

    @Volatile
    private var setupSucceeded = false

    @Volatile
    var isConnected: Boolean = false
        private set

    @Volatile
    var lastInboundMs: Long = 0L
        private set

    fun connect(
        systemInstruction: String,
        voiceName: String = "Leda",
        lowBandwidth: Boolean = false,
        resumptionHandle: String? = null,
        enableSessionExtensions: Boolean = true,
        includeTools: Boolean = true
    ) {
        val cleanKey = apiKey.trim()
        if (cleanKey.isEmpty()) {
            listener.onError("Gemini API key is missing. Add it in Settings.")
            return
        }
        closedByClient = false
        setupSucceeded = false
        deduplicator.clear()

        val request = Request.Builder()
            .url("$WS_BASE?key=$cleanKey")
            .build()

        val chosenClient = if (lowBandwidth) slowClient else fastClient
        webSocket = chosenClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                lastInboundMs = System.currentTimeMillis()
                val setupPayload = buildSetupPayload(
                    systemInstruction = systemInstruction,
                    voiceName = voiceName,
                    resumptionHandle = resumptionHandle,
                    enableSessionExtensions = enableSessionExtensions,
                    includeTools = includeTools
                )
                webSocket.send(setupPayload.toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                handleIncomingJson(text)
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                handleIncomingJson(bytes.utf8())
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                isConnected = false
                if (!closedByClient) {
                    val code = response?.code ?: 0
                    val codeInfo = response?.code?.let { " (HTTP $it)" }.orEmpty()
                    val detail = if (code == 0) {
                        t.message?.trim()?.take(60)?.takeIf { it.isNotEmpty() }?.let { " ($it)" }.orEmpty()
                    } else {
                        ""
                    }
                    val reason = when (response?.code) {
                        401, 403 -> "Authentication failed$codeInfo. Check your Gemini API key."
                        404 -> "Live model unavailable$codeInfo."
                        429 -> "Rate limit reached$codeInfo. Try again shortly."
                        else -> "Connection interrupted$codeInfo$detail."
                    }
                    if (!setupSucceeded && (code == 404 || code == 429)) {
                        listener.onSetupRejected(code, reason)
                    } else {
                        listener.onError(reason)
                    }
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                isConnected = false
                if (!closedByClient) {
                    val lower = reason.lowercase()
                    val rejectedBeforeSetup = !setupSucceeded && (
                        code == 1003 || code == 1007 || code == 1008 ||
                            lower.contains("not found") ||
                            lower.contains("unsupported") ||
                            lower.contains("invalid") ||
                            lower.contains("handle")
                        )
                    if (rejectedBeforeSetup) {
                        listener.onSetupRejected(code, reason.ifBlank { "Live setup rejected ($code)." })
                    } else {
                        listener.onClosed()
                    }
                }
            }
        })
    }

    fun sendAudio(pcmBytes: ByteArray): Boolean {
        val ws = webSocket ?: return false
        if (pcmBytes.isEmpty()) return false
        val encoded = Base64.encodeToString(pcmBytes, Base64.NO_WRAP)
        val chunkObj = JSONObject()
            .put("mimeType", AUDIO_MIME_TYPE)
            .put("data", encoded)
        val realtimeInput = if (model.contains("2.5-flash", ignoreCase = true)) {
            JSONObject().put("mediaChunks", JSONArray().put(chunkObj))
        } else {
            JSONObject().put("audio", chunkObj)
        }
        val msg = JSONObject().put("realtimeInput", realtimeInput)
        return ws.send(msg.toString())
    }

    fun sendVideoFrame(jpegBytes: ByteArray): Boolean {
        val ws = webSocket ?: return false
        if (jpegBytes.isEmpty()) return false
        val encoded = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
        val msg = JSONObject().put(
            "realtimeInput",
            JSONObject().put(
                "video",
                JSONObject()
                    .put("mimeType", "image/jpeg")
                    .put("data", encoded)
            )
        )
        return ws.send(msg.toString())
    }

    fun sendToolResponse(id: String, name: String, resultJson: JSONObject): Boolean {
        val ws = webSocket ?: return false
        val responseEntry = JSONObject()
            .put("id", id)
            .put("name", name)
            .put("response", resultJson)
        val msg = JSONObject().put(
            "toolResponse",
            JSONObject().put("functionResponses", JSONArray().put(responseEntry))
        )
        return ws.send(msg.toString())
    }

    fun sendClientTextTurn(text: String): Boolean {
        val ws = webSocket ?: return false
        val clean = text.trim()
        if (clean.isEmpty()) return false
        val turn = JSONObject()
            .put("role", "user")
            .put("parts", JSONArray().put(JSONObject().put("text", clean)))
        val msg = JSONObject().put(
            "clientContent",
            JSONObject()
                .put("turns", JSONArray().put(turn))
                .put("turnComplete", true)
        )
        return ws.send(msg.toString())
    }

    fun disconnect() {
        closedByClient = true
        isConnected = false
        val ws = webSocket
        webSocket = null
        ws?.close(1000, "Session ended")
    }

    /** Immediately aborts a half-open or stalled WebSocket without waiting for close handshake. */
    fun forceClose() {
        closedByClient = true
        isConnected = false
        val ws = webSocket
        webSocket = null
        runCatching { ws?.cancel() }
    }

    internal fun buildSetupPayload(
        systemInstruction: String,
        voiceName: String,
        resumptionHandle: String? = null,
        enableSessionExtensions: Boolean = true,
        includeTools: Boolean = true
    ): JSONObject {
        val declarations = if (includeTools) LiaToolCatalog.declarations() else JSONArray()
        val setup = JSONObject()
            .put("model", model)
            .put(
                "generationConfig",
                JSONObject()
                    .put("responseModalities", JSONArray().put("AUDIO"))
                    .put(
                        "speechConfig",
                        JSONObject().put(
                            "voiceConfig",
                            JSONObject().put(
                                "prebuiltVoiceConfig",
                                JSONObject().put("voiceName", voiceName.ifBlank { "Leda" })
                            )
                        )
                    )
            )
            .put(
                "systemInstruction",
                JSONObject().put(
                    "parts",
                    JSONArray().put(JSONObject().put("text", systemInstruction))
                )
            )
            .put("inputAudioTranscription", JSONObject())
            .put("outputAudioTranscription", JSONObject())

        if (enableSessionExtensions) {
            val sessionResumption = JSONObject().apply {
                val cleanHandle = resumptionHandle?.trim().orEmpty()
                if (cleanHandle.isNotEmpty()) {
                    put("handle", cleanHandle)
                }
            }
            // Prevents 15-min audio / 2-min video token cutoff so live chat runs continuously.
            setup.put("contextWindowCompression", JSONObject().put("slidingWindow", JSONObject()))
            // Keeps conversation state across WebSocket refreshes (never sets transparent=true).
            setup.put("sessionResumption", sessionResumption)
        }

        if (includeTools && declarations.length() > 0) {
            setup.put(
                "tools",
                JSONArray().put(JSONObject().put("functionDeclarations", declarations))
            )
        }
        return JSONObject().put("setup", setup)
    }

    private fun handleIncomingJson(raw: String) {
        lastInboundMs = System.currentTimeMillis()
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return

        root.optJSONObject("sessionResumptionUpdate")?.let { update ->
            val newHandle = update.optString("newHandle").trim()
            val resumable = if (update.has("resumable")) {
                update.optBoolean("resumable", false)
            } else {
                newHandle.isNotEmpty()
            }
            if (resumable && newHandle.isNotEmpty()) {
                listener.onSessionResumptionHandle(newHandle)
            }
            return
        }
        if (root.has("goAway")) {
            listener.onGoAway()
            return
        }

        if (root.has("setupComplete")) {
            setupSucceeded = true
            isConnected = true
            listener.onSetupComplete()
        }

        val toolCall = root.optJSONObject("toolCall")
        if (toolCall != null) {
            val calls = toolCall.optJSONArray("functionCalls")
            if (calls != null) {
                for (i in 0 until calls.length()) {
                    val call = calls.optJSONObject(i) ?: continue
                    val id = call.optString("id")
                    val name = call.optString("name")
                    val args = call.optJSONObject("args") ?: JSONObject()
                    if (name.isNotBlank() && deduplicator.shouldProcess(id)) {
                        listener.onToolCall(id, name, args)
                    }
                }
            }
        }

        val serverContent = root.optJSONObject("serverContent") ?: return

        if (serverContent.optBoolean("interrupted", false)) {
            listener.onInterrupted()
        }

        val inputTranscript = serverContent.optJSONObject("inputTranscription")
            ?.optString("text")
            .orEmpty()
        if (inputTranscript.isNotBlank()) {
            listener.onInputTranscript(inputTranscript)
        }

        val outputTranscript = serverContent.optJSONObject("outputTranscription")
            ?.optString("text")
            .orEmpty()
        if (outputTranscript.isNotBlank()) {
            listener.onOutputTranscript(outputTranscript)
        }

        val parts = serverContent.optJSONObject("modelTurn")?.optJSONArray("parts")
        if (parts != null) {
            for (i in 0 until parts.length()) {
                val part = parts.optJSONObject(i) ?: continue
                val inlineData = part.optJSONObject("inlineData") ?: continue
                val mime = inlineData.optString("mimeType")
                val data = inlineData.optString("data")
                if (mime.startsWith("audio/pcm", ignoreCase = true) && data.isNotBlank()) {
                    val decoded = runCatching { Base64.decode(data, Base64.DEFAULT) }.getOrNull()
                    if (decoded != null && decoded.isNotEmpty()) {
                        listener.onAudioChunk(decoded)
                    }
                }
            }
        }

        if (serverContent.optBoolean("turnComplete", false)) {
            listener.onTurnComplete()
        }
    }
}
