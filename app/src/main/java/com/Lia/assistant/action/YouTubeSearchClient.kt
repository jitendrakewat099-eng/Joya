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

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    internal fun buildSearchUrl(query: String, apiKey: String): String {
        val encodedQuery = URLEncoder.encode(query.trim(), Charsets.UTF_8.name())
        val encodedKey = URLEncoder.encode(apiKey.trim(), Charsets.UTF_8.name())
        return "$SEARCH_ENDPOINT?part=snippet&type=video&maxResults=1&q=$encodedQuery&key=$encodedKey"
    }

    internal fun extractFirstVideoMatch(rawJson: String): YouTubeVideoMatch? = runCatching {
        val root = JSONObject(rawJson)
        val items = root.optJSONArray("items") ?: return null
        for (i in 0 until items.length()) {
            val item = items.optJSONObject(i) ?: continue
            val videoId = item.optJSONObject("id")?.optString("videoId")?.trim().orEmpty()
            if (videoId.isNotEmpty()) {
                val snippet = item.optJSONObject("snippet")
                return YouTubeVideoMatch(
                    videoId = videoId,
                    title = snippet?.optString("title")?.trim().orEmpty(),
                    channelTitle = snippet?.optString("channelTitle")?.trim().orEmpty()
                )
            }
        }
        null
    }.getOrNull()

    suspend fun searchFirstVideo(apiKey: String, query: String): YouTubeVideoMatch? =
        withContext(Dispatchers.IO) {
            val cleanKey = apiKey.trim()
            val cleanQuery = query.trim()
            if (cleanKey.isEmpty() || cleanQuery.isEmpty()) return@withContext null

            val request = Request.Builder()
                .url(buildSearchUrl(cleanQuery, cleanKey))
                .get()
                .build()

            runCatching {
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use null
                    val body = response.body?.string().orEmpty()
                    if (body.isBlank()) return@use null
                    extractFirstVideoMatch(body)
                }
            }.getOrNull()
        }
}
