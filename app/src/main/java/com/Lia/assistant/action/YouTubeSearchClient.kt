package com.Lia.assistant.action

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class YouTubeVideoMatch(
    val videoId: String,
    val title: String = "",
    val channelTitle: String = ""
)

/**
 * Lightweight YouTube Data API v3 search client that resolves a song query
 * to the first playable videoId for direct launch in the YouTube app.
 * Never logs API keys or full authenticated URLs.
 */
object YouTubeSearchClient {
    private const val SEARCH_ENDPOINT = "https://www.googleapis.com/youtube/v3/search"
    const val DEFAULT_MAX_RESULTS = 5

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    internal fun buildSearchUrl(
        query: String,
        apiKey: String,
        maxResults: Int = DEFAULT_MAX_RESULTS
    ): String {
        val safeMax = maxResults.coerceIn(1, 25)
        val encodedQuery = URLEncoder.encode(query.trim(), Charsets.UTF_8.name())
        val encodedKey = URLEncoder.encode(apiKey.trim(), Charsets.UTF_8.name())
        return "$SEARCH_ENDPOINT?part=snippet&type=video&maxResults=$safeMax&q=$encodedQuery&key=$encodedKey"
    }

    internal fun extractVideoMatches(
        rawJson: String,
        maxCount: Int = DEFAULT_MAX_RESULTS
    ): List<YouTubeVideoMatch> = runCatching {
        val root = JSONObject(rawJson)
        val items = root.optJSONArray("items") ?: return emptyList()
        val results = mutableListOf<YouTubeVideoMatch>()
        val limit = maxCount.coerceAtLeast(1)
        for (i in 0 until items.length()) {
            if (results.size >= limit) break
            val item = items.optJSONObject(i) ?: continue
            val videoId = item.optJSONObject("id")?.optString("videoId")?.trim().orEmpty()
            if (videoId.isNotEmpty()) {
                val snippet = item.optJSONObject("snippet")
                results.add(
                    YouTubeVideoMatch(
                        videoId = videoId,
                        title = snippet?.optString("title")?.trim().orEmpty(),
                        channelTitle = snippet?.optString("channelTitle")?.trim().orEmpty()
                    )
                )
            }
        }
        results
    }.getOrDefault(emptyList())

    internal fun extractFirstVideoMatch(rawJson: String): YouTubeVideoMatch? =
        extractVideoMatches(rawJson, maxCount = 1).firstOrNull()

    suspend fun searchTopVideos(
        apiKey: String,
        query: String,
        maxResults: Int = DEFAULT_MAX_RESULTS
    ): List<YouTubeVideoMatch> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        val cleanQuery = query.trim()
        if (cleanKey.isEmpty() || cleanQuery.isEmpty()) return@withContext emptyList()

        val request = Request.Builder()
            .url(buildSearchUrl(cleanQuery, cleanKey, maxResults))
            .get()
            .build()

        runCatching {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use emptyList()
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) return@use emptyList()
                extractVideoMatches(body, maxResults)
            }
        }.getOrDefault(emptyList())
    }

    suspend fun searchFirstVideo(apiKey: String, query: String): YouTubeVideoMatch? =
        searchTopVideos(apiKey, query, maxResults = 1).firstOrNull()
}
