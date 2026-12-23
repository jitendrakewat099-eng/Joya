package com.Lia.assistant.voice

import android.content.Context
import com.Lia.assistant.data.NovaPreferences
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class WebSearchResultItem(
    val title: String,
    val snippet: String,
    val url: String,
    val source: String
)

data class QueuedWebSearch(
    val id: String,
    val query: String,
    val language: String,
    val freshness: String,
    val maxResults: Int,
    val createdAtMs: Long
)

object OfflineSearchQueue {
    private const val KEY_QUEUE = "zoya_offline_search_queue"
    private const val MAX_ITEMS = 20

    fun parseList(rawJson: String): List<QueuedWebSearch> {
        if (rawJson.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(rawJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val q = o.optString("query").trim()
                    if (q.length < 2) continue
                    add(
                        QueuedWebSearch(
                            id = o.optString("id").ifBlank { "sq_$i" },
                            query = q,
                            language = o.optString("language", "hi"),
                            freshness = o.optString("freshness", "any"),
                            maxResults = o.optInt("max_results", 5).coerceIn(1, 8),
                            createdAtMs = o.optLong("created_at_ms", 0L)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun serialize(items: List<QueuedWebSearch>): String {
        val arr = JSONArray()
        items.takeLast(MAX_ITEMS).forEach { s ->
            arr.put(
                JSONObject()
                    .put("id", s.id)
                    .put("query", s.query)
                    .put("language", s.language)
                    .put("freshness", s.freshness)
                    .put("max_results", s.maxResults)
                    .put("created_at_ms", s.createdAtMs)
            )
        }
        return arr.toString()
    }

    fun enqueue(
        context: Context,
        query: String,
        language: String,
        freshness: String,
        maxResults: Int,
        nowMs: Long = System.currentTimeMillis()
    ): QueuedWebSearch {
        val list = list(context).toMutableList()
        val item = QueuedWebSearch(
            id = UUID.randomUUID().toString().take(8),
            query = query.trim(),
            language = language,
            freshness = freshness,
            maxResults = maxResults.coerceIn(1, 8),
            createdAtMs = nowMs
        )
        list.add(item)
        NovaPreferences.putString(context, KEY_QUEUE, serialize(list))
        return item
    }

    fun list(context: Context): List<QueuedWebSearch> =
        parseList(NovaPreferences.getString(context, KEY_QUEUE, ""))

    fun pendingCount(context: Context): Int = list(context).size
}

/**
 * Weak-network-resilient real web lookup backed by DuckDuckGo Instant Answer + Wikipedia Search API
 * (no hardcoded search API key required), with TTL response caching and offline queueing.
 */
object WebSearchService {
    private const val CACHE_TTL_MS = 10 * 60_000L

    private data class CacheEntry(val savedAtMs: Long, val payload: JSONObject)

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(7, TimeUnit.SECONDS)
        .callTimeout(9, TimeUnit.SECONDS)
        .build()

    fun cacheKey(query: String, language: String, freshness: String): String =
        "${language.lowercase(Locale.ROOT)}|${freshness.lowercase(Locale.ROOT)}|${query.trim().lowercase(Locale.ROOT)}"

    fun stripHtml(raw: String): String = raw
        .replace(Regex("<[^>]+>"), " ")
        .replace("&quot;", "\"")
        .replace("&amp;", "&")
        .replace("&#39;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace(Regex("\\s+"), " ")
        .trim()

    fun parseDuckDuckGoJson(rawJson: String, maxResults: Int): List<WebSearchResultItem> {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
        val out = mutableListOf<WebSearchResultItem>()
        val abstractText = stripHtml(root.optString("AbstractText"))
        if (abstractText.isNotEmpty()) {
            out += WebSearchResultItem(
                title = root.optString("Heading").ifBlank { "Summary" },
                snippet = abstractText.take(280),
                url = root.optString("AbstractURL"),
                source = "DuckDuckGo"
            )
        }
        val answer = stripHtml(root.optString("Answer"))
        if (answer.isNotEmpty() && out.size < maxResults) {
            out += WebSearchResultItem(
                title = "Instant Answer",
                snippet = answer.take(240),
                url = root.optString("AbstractURL"),
                source = "DuckDuckGo"
            )
        }
        val related = root.optJSONArray("RelatedTopics")
        if (related != null) {
            for (i in 0 until related.length()) {
                if (out.size >= maxResults) break
                val item = related.optJSONObject(i) ?: continue
                val text = stripHtml(item.optString("Text"))
                val url = item.optString("FirstURL")
                if (text.isNotEmpty()) {
                    out += WebSearchResultItem(
                        title = text.substringBefore(" - ").take(80),
                        snippet = text.take(220),
                        url = url,
                        source = "DuckDuckGo"
                    )
                }
            }
        }
        return out.take(maxResults)
    }

    fun parseWikipediaJson(rawJson: String, langHost: String, maxResults: Int): List<WebSearchResultItem> {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
        val arr = root.optJSONObject("query")?.optJSONArray("search") ?: return emptyList()
        val out = mutableListOf<WebSearchResultItem>()
        for (i in 0 until arr.length()) {
            if (out.size >= maxResults) break
            val entry = arr.optJSONObject(i) ?: continue
            val title = entry.optString("title").trim()
            val snippet = stripHtml(entry.optString("snippet"))
            if (title.isEmpty()) continue
            val encodedTitle = URLEncoder.encode(title.replace(' ', '_'), StandardCharsets.UTF_8.name())
            out += WebSearchResultItem(
                title = title,
                snippet = snippet.take(240),
                url = "https://$langHost.wikipedia.org/wiki/$encodedTitle",
                source = "Wikipedia ($langHost)"
            )
        }
        return out
    }

    fun search(context: Context, args: JSONObject): JSONObject {
        val query = args.optString("query").trim()
        val language = args.optString("language", "hi").lowercase(Locale.ROOT).let {
            if (it in setOf("hi", "en", "hinglish")) it else "hi"
        }
        val freshness = args.optString("freshness", "any").lowercase(Locale.ROOT).let {
            if (it == "recent") "recent" else "any"
        }
        val maxResults = args.optInt("max_results", 5).coerceIn(1, 8)
        val queueIfOffline = args.optBoolean("queue_if_offline", true)

        val actionBlock = ZoyaCallHelper.buildActionBlock(
            app = "WebSearch",
            intent = "web_search:$freshness",
            target = query,
            authRequired = false,
            fallbackIfOffline = if (queueIfOffline) "queued_locally_for_retry" else "fail_when_offline"
        )

        if (query.length < 2) {
            return JSONObject()
                .put("result", "query_too_short")
                .put("action_block", actionBlock)
        }

        val key = cacheKey(query, language, freshness)
        val now = System.currentTimeMillis()
        cache[key]?.let { cached ->
            if (now - cached.savedAtMs < CACHE_TTL_MS) {
                return JSONObject(cached.payload.toString())
                    .put("cached", true)
                    .put("action_block", actionBlock)
            }
        }

        if (!NetworkResilience.isOnline(context)) {
            if (queueIfOffline) {
                val queued = OfflineSearchQueue.enqueue(context, query, language, freshness, maxResults, now)
                return JSONObject()
                    .put("result", "queued_offline")
                    .put("query", query)
                    .put("queue_id", queued.id)
                    .put("pending_search_count", OfflineSearchQueue.pendingCount(context))
                    .put("note", "नेटवर्क ऑफ़लाइन है; यह सर्च क़तार में सेव हो गई है।")
                    .put("action_block", actionBlock)
            }
            return JSONObject()
                .put("result", "offline")
                .put("query", query)
                .put("action_block", actionBlock)
        }

        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val googleUrl = "https://www.google.com/search?q=$encoded"
        val items = mutableListOf<WebSearchResultItem>()

        // 1. DuckDuckGo Instant Answer
        val ddgBody = fetchText("https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1")
        if (ddgBody != null) {
            items += parseDuckDuckGoJson(ddgBody, maxResults)
        }

        // 2. Wikipedia search in preferred language (with English fallback if sparse)
        if (items.size < maxResults) {
            val primaryWiki = if (language == "en") "en" else "hi"
            val wikiUrl = "https://$primaryWiki.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&srlimit=$maxResults&format=json"
            val wikiBody = fetchText(wikiUrl)
            if (wikiBody != null) {
                items += parseWikipediaJson(wikiBody, primaryWiki, maxResults - items.size)
            }
            if (items.size < 2 && primaryWiki != "en") {
                val enUrl = "https://en.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&srlimit=$maxResults&format=json"
                val enBody = fetchText(enUrl)
                if (enBody != null) {
                    items += parseWikipediaJson(enBody, "en", maxResults - items.size)
                }
            }
        }

        val arr = JSONArray()
        items.take(maxResults).forEach { r ->
            arr.put(
                JSONObject()
                    .put("title", r.title)
                    .put("snippet", r.snippet)
                    .put("url", r.url)
                    .put("source", r.source)
            )
        }

        val payload = JSONObject()
            .put("result", if (items.isNotEmpty()) "ok" else "no_instant_results")
            .put("query", query)
            .put("language", language)
            .put("freshness", freshness)
            .put("count", arr.length())
            .put("results", arr)
            .put("google_search_url", googleUrl)
            .put("cached", false)
            .put(
                "note",
                if (freshness == "recent") {
                    "Instant DuckDuckGo/Wikipedia lookup returned. For breaking live headlines, open google_search_url."
                } else {
                    "Summarize clearly and briefly in the requested language."
                }
            )

        if (items.isNotEmpty()) {
            cache[key] = CacheEntry(now, payload)
        }
        return JSONObject(payload.toString()).put("action_block", actionBlock)
    }

    private fun fetchText(url: String): String? = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "ZoyaAssistant/1.0 (Android)")
            .build()
        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            resp.body?.string()
        }
    }.getOrNull()
}
