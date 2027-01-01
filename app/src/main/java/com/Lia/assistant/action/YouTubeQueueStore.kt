package com.Lia.assistant.action

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * In-memory queue holding the last up to 5 YouTube Data API v3 search results
 * so "अगला गाना" and "पिछला गाना" can switch tracks directly in the YouTube app.
 */
object YouTubeQueueStore {
    private val lock = Any()
    private var query: String = ""
    private var items: List<YouTubeVideoMatch> = emptyList()
    private var index: Int = -1

    private val _nowPlaying = MutableStateFlow<YouTubeVideoMatch?>(null)
    val nowPlaying: StateFlow<YouTubeVideoMatch?> = _nowPlaying.asStateFlow()

    data class QueueStep(
        val match: YouTubeVideoMatch,
        val index: Int,
        val total: Int,
        val query: String
    )

    fun setQueue(searchQuery: String, results: List<YouTubeVideoMatch>): QueueStep? = synchronized(lock) {
        val clean = results.take(YouTubeSearchClient.DEFAULT_MAX_RESULTS)
        if (clean.isEmpty()) {
            query = ""
            items = emptyList()
            index = -1
            return null
        }
        query = searchQuery.trim()
        items = clean
        index = 0
        QueueStep(match = items[0], index = 0, total = items.size, query = query)
    }

    fun next(): QueueStep? = synchronized(lock) {
        if (items.isEmpty() || index + 1 >= items.size) return null
        index += 1
        QueueStep(match = items[index], index = index, total = items.size, query = query)
    }

    fun previous(): QueueStep? = synchronized(lock) {
        if (items.isEmpty() || index - 1 < 0) return null
        index -= 1
        QueueStep(match = items[index], index = index, total = items.size, query = query)
    }

    fun markOpened(match: YouTubeVideoMatch) {
        _nowPlaying.value = match
    }

    fun dismissNowPlaying() {
        _nowPlaying.value = null
    }

    fun hasQueue(): Boolean = synchronized(lock) { items.isNotEmpty() }

    fun size(): Int = synchronized(lock) { items.size }

    fun currentIndex(): Int = synchronized(lock) { index }

    fun clear() = synchronized(lock) {
        query = ""
        items = emptyList()
        index = -1
        _nowPlaying.value = null
    }
}
