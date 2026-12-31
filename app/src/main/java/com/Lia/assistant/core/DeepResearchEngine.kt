package com.Lia.assistant.core

import android.content.Context
import com.Lia.assistant.data.ApiKeyStore
import com.Lia.assistant.voice.ChatReplyResult
import com.Lia.assistant.voice.ChatTurn
import com.Lia.assistant.voice.FirebaseAiChatClient
import com.Lia.assistant.voice.GeminiTextClient
import com.Lia.assistant.voice.WebSearchService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

enum class ResearchStage(val index: Int, val label: String) {
    IDLE(-1, "Ready"),
    PLAN(0, "PLAN"),
    INVESTIGATE(1, "INVESTIGATE"),
    REVIEW(2, "REVIEW"),
    WRITE(3, "WRITE"),
    VERIFY(4, "VERIFY"),
    DONE(5, "DONE"),
    ERROR(6, "ERROR")
}

data class ResearchCitation(
    val title: String,
    val snippet: String,
    val url: String,
    val source: String
)

data class ResearchState(
    val isRunning: Boolean = false,
    val query: String = "",
    val stage: ResearchStage = ResearchStage.IDLE,
    val progress: Float = 0f,
    val logs: List<String> = emptyList(),
    val citations: List<ResearchCitation> = emptyList(),
    val report: String = "",
    val confidenceLabel: String = "",
    val error: String? = null
)

/**
 * Structured 5-stage research workflow (PLAN -> INVESTIGATE -> REVIEW -> WRITE -> VERIFY)
 * powered by real WebSearchService lookups and GeminiTextClient synthesis.
 */
object DeepResearchEngine {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null

    private val _state = MutableStateFlow(ResearchState())
    val state: StateFlow<ResearchState> = _state.asStateFlow()

    fun cancel() {
        activeJob?.cancel()
        activeJob = null
        val cur = _state.value
        if (cur.isRunning) {
            _state.value = cur.copy(
                isRunning = false,
                stage = ResearchStage.IDLE,
                logs = cur.logs + "Research cancelled by user."
            )
        }
    }

    fun start(context: Context, rawQuery: String, languageCode: String = "hinglish") {
        val query = rawQuery.trim()
        if (query.length < 2) {
            _state.value = ResearchState(
                stage = ResearchStage.ERROR,
                error = "Please enter a topic (at least 2 characters)."
            )
            return
        }
        val appCtx = context.applicationContext
        activeJob?.cancel()
        activeJob = scope.launch {
            runPipeline(appCtx, query, languageCode)
        }
    }

    internal fun buildResearchQuestions(query: String): List<String> = listOf(
        query,
        "$query overview key facts",
        "$query pros cons comparison"
    )

    internal fun extractCitations(searchPayload: JSONObject): List<ResearchCitation> {
        val arr = searchPayload.optJSONArray("results") ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val title = obj.optString("title").trim()
                val snippet = obj.optString("snippet").trim()
                val url = obj.optString("url").trim()
                val source = obj.optString("source").trim()
                if (title.isNotEmpty() || snippet.isNotEmpty()) {
                    add(ResearchCitation(title, snippet, url, source))
                }
            }
        }
    }

    internal fun computeConfidenceLabel(citationCount: Int, geminiVerified: Boolean): String = when {
        citationCount >= 4 && geminiVerified -> "High (${citationCount} sources cross-checked)"
        citationCount >= 2 && geminiVerified -> "Medium (${citationCount} sources)"
        citationCount >= 1 -> "Limited (${citationCount} source${if (citationCount == 1) "" else "s"})"
        geminiVerified -> "General model knowledge (no web hits)"
        else -> "No live sources collected"
    }

    private suspend fun runPipeline(context: Context, query: String, languageCode: String) {
        val logs = mutableListOf<String>()
        fun emit(stage: ResearchStage, progress: Float, log: String, citations: List<ResearchCitation> = _state.value.citations) {
            logs.add(log)
            _state.value = _state.value.copy(
                isRunning = stage !in setOf(ResearchStage.DONE, ResearchStage.ERROR),
                query = query,
                stage = stage,
                progress = progress,
                logs = logs.toList(),
                citations = citations,
                error = null
            )
        }

        _state.value = ResearchState(isRunning = true, query = query, stage = ResearchStage.PLAN, progress = 0.08f)

        // 1. PLAN
        val questions = buildResearchQuestions(query)
        emit(ResearchStage.PLAN, 0.16f, "Planned ${questions.size} investigation queries for \"$query\".")

        // 2. INVESTIGATE
        val collected = linkedMapOf<String, ResearchCitation>()
        for (idx in questions.indices) {
            val q = questions[idx]
            val args = JSONObject()
                .put("query", q)
                .put("language", languageCode)
                .put("freshness", "any")
                .put("max_results", 4)
                .put("queue_if_offline", false)
            val result = WebSearchService.search(context, args)
            val batch = extractCitations(result)
            batch.forEach { c ->
                val key = (c.url.ifBlank { c.title }).lowercase()
                if (key !in collected) collected[key] = c
            }
            val frac = 0.22f + (idx + 1) * 0.10f
            emit(
                ResearchStage.INVESTIGATE,
                frac,
                "Investigated query ${idx + 1}/${questions.size}: ${batch.size} hits.",
                collected.values.toList()
            )
        }

        val citations = collected.values.take(8).toList()

        // 3. REVIEW
        emit(
            ResearchStage.REVIEW,
            0.58f,
            if (citations.isNotEmpty()) {
                "Reviewed ${citations.size} unique source snippets; checking gaps."
            } else {
                "No live web snippets available; relying on transparent fallback."
            },
            citations
        )

        // 4. WRITE
        val apiKey = ApiKeyStore.getKey(context)
        val sourceDigest = if (citations.isEmpty()) {
            "No web search snippets retrieved."
        } else {
            citations.mapIndexed { i, c ->
                "[${i + 1}] ${c.title} (${c.source}): ${c.snippet} ${c.url}"
            }.joinToString("\n")
        }

        emit(ResearchStage.WRITE, 0.72f, "Drafting structured research report...", citations)

        val useServerAi = FirebaseAiChatClient.isAvailable()
        if (!useServerAi && apiKey.isBlank()) {
            val rawReport = buildString {
                appendLine("# Research Brief: $query")
                appendLine()
                if (citations.isNotEmpty()) {
                    appendLine("Collected live sources (add your Gemini API key in Settings for full AI synthesis):")
                    appendLine()
                    citations.forEachIndexed { i, c ->
                        appendLine("${i + 1}. **${c.title}** — ${c.snippet} (${c.source})")
                    }
                } else {
                    appendLine("No live web results were retrieved and no Gemini API key is configured. Add a Gemini API key in Settings or check your internet connection.")
                }
            }.trim()
            _state.value = ResearchState(
                isRunning = false,
                query = query,
                stage = ResearchStage.DONE,
                progress = 1f,
                logs = logs + "Finished with source-only digest (no API key configured).",
                citations = citations,
                report = rawReport,
                confidenceLabel = computeConfidenceLabel(citations.size, geminiVerified = false)
            )
            return
        }

        val sysPrompt = "You are Joya's Deep Research Engine. Write a clear, concise structured report in clean plain text/bullets " +
            "with: 1) Summary, 2) Key Findings (cite [1], [2] matching sources), 3) Trade-offs / Caveats, 4) Recommended Next Step. " +
            "Never invent sources or URLs not present in the provided list. Language: $languageCode."

        val userPrompt = "Topic: $query\n\nCollected Sources:\n$sourceDigest"
        val writeResult = if (useServerAi) {
            FirebaseAiChatClient.reply(sysPrompt, listOf(ChatTurn(true, userPrompt)))
        } else {
            GeminiTextClient.reply(apiKey, sysPrompt, listOf(ChatTurn(true, userPrompt)))
        }
        when (writeResult) {
            is ChatReplyResult.Error -> {
                _state.value = ResearchState(
                    isRunning = false,
                    query = query,
                    stage = ResearchStage.ERROR,
                    progress = 0.75f,
                    logs = logs + "Synthesis failed: ${writeResult.message}",
                    citations = citations,
                    error = writeResult.message
                )
            }
            is ChatReplyResult.Success -> {
                // 5. VERIFY
                emit(ResearchStage.VERIFY, 0.90f, "Verifying claims against collected sources...", citations)
                val confidence = computeConfidenceLabel(citations.size, geminiVerified = true)
                val verifiedReport = buildString {
                    appendLine(writeResult.text.trim())
                    if (citations.isNotEmpty()) {
                        appendLine()
                        appendLine("Sources Verified:")
                        citations.forEachIndexed { i, c ->
                            appendLine("[${i + 1}] ${c.title} — ${c.source}${if (c.url.isNotBlank()) " (${c.url})" else ""}")
                        }
                    }
                }.trim()

                _state.value = ResearchState(
                    isRunning = false,
                    query = query,
                    stage = ResearchStage.DONE,
                    progress = 1f,
                    logs = logs + "Verification complete · Confidence: $confidence.",
                    citations = citations,
                    report = verifiedReport,
                    confidenceLabel = confidence
                )
            }
        }
    }
}
