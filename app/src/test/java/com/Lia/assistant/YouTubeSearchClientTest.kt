package com.Lia.assistant

import com.Lia.assistant.action.YouTubeQueueStore
import com.Lia.assistant.action.YouTubeSearchClient
import com.Lia.assistant.action.YouTubeVideoMatch
import com.Lia.assistant.core.VoiceControlIntent
import com.Lia.assistant.core.VoiceControlIntentParser
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeSearchClientTest {

    @After
    fun tearDown() {
        YouTubeQueueStore.clear()
    }

    @Test
    fun buildSearchUrlTargetsYouTubeV3WithTop5ResultsAndEncodedQuery() {
        val url = YouTubeSearchClient.buildSearchUrl("तुम ही हो Arijit Singh", "test_key_123")
        assertTrue(url.startsWith("https://www.googleapis.com/youtube/v3/search?"))
        assertTrue(url.contains("part=snippet"))
        assertTrue(url.contains("type=video"))
        assertTrue(url.contains("maxResults=5"))
        assertTrue(url.contains("key=test_key_123"))
        assertTrue(url.contains("Arijit+Singh"))
    }

    @Test
    fun extractVideoMatchesCollectsUpToFiveValidVideosAndSkipsChannels() {
        val sampleJson = """
            {
              "items": [
                { "id": { "kind": "youtube#channel", "channelId": "UC123" } },
                { "id": { "kind": "youtube#video", "videoId": "v1" }, "snippet": { "title": "Song 1", "channelTitle": "C1" } },
                { "id": { "kind": "youtube#video", "videoId": "v2" }, "snippet": { "title": "Song 2", "channelTitle": "C2" } },
                { "id": { "kind": "youtube#video", "videoId": "v3" }, "snippet": { "title": "Song 3", "channelTitle": "C3" } },
                { "id": { "kind": "youtube#video", "videoId": "v4" }, "snippet": { "title": "Song 4", "channelTitle": "C4" } },
                { "id": { "kind": "youtube#video", "videoId": "v5" }, "snippet": { "title": "Song 5", "channelTitle": "C5" } },
                { "id": { "kind": "youtube#video", "videoId": "v6" }, "snippet": { "title": "Song 6", "channelTitle": "C6" } }
              ]
            }
        """.trimIndent()

        val list = YouTubeSearchClient.extractVideoMatches(sampleJson)
        assertEquals(5, list.size)
        assertEquals("v1", list.first().videoId)
        assertEquals("v5", list.last().videoId)

        val first = YouTubeSearchClient.extractFirstVideoMatch(sampleJson)
        assertNotNull(first)
        assertEquals("v1", first?.videoId)
        assertEquals("Song 1", first?.title)
        assertEquals("C1", first?.channelTitle)
    }

    @Test
    fun extractFirstVideoMatchReturnsNullOnEmptyOrMalformedJson() {
        assertNull(YouTubeSearchClient.extractFirstVideoMatch("""{"items":[]}"""))
        assertNull(YouTubeSearchClient.extractFirstVideoMatch("not-json"))
    }

    @Test
    fun queueStoreNavigatesNextAndPreviousWithinBounds() {
        assertFalse(YouTubeQueueStore.hasQueue())
        assertNull(YouTubeQueueStore.next())
        assertNull(YouTubeQueueStore.previous())

        val matches = (1..6).map { YouTubeVideoMatch(videoId = "id_$it", title = "Track $it") }
        val first = YouTubeQueueStore.setQueue("hindi songs", matches)
        assertNotNull(first)
        assertEquals(5, YouTubeQueueStore.size())
        assertEquals("id_1", first?.match?.videoId)
        assertEquals(0, YouTubeQueueStore.currentIndex())

        // Cannot go before the first track
        assertNull(YouTubeQueueStore.previous())

        val second = YouTubeQueueStore.next()
        assertEquals("id_2", second?.match?.videoId)
        assertEquals(1, second?.index)

        val backToFirst = YouTubeQueueStore.previous()
        assertEquals("id_1", backToFirst?.match?.videoId)
        assertEquals(0, backToFirst?.index)

        // Advance to 5th track and verify end bound
        repeat(4) { assertNotNull(YouTubeQueueStore.next()) }
        assertEquals(4, YouTubeQueueStore.currentIndex())
        assertNull(YouTubeQueueStore.next())

        // Now playing card state
        assertNull(YouTubeQueueStore.nowPlaying.value)
        YouTubeQueueStore.markOpened(matches.first())
        assertEquals("id_1", YouTubeQueueStore.nowPlaying.value?.videoId)
        YouTubeQueueStore.dismissNowPlaying()
        assertNull(YouTubeQueueStore.nowPlaying.value)
    }

    @Test
    fun voiceControlIntentParserRecognizesNextAndPreviousSongInHindiAndEnglish() {
        assertEquals(VoiceControlIntent.NEXT_SONG, VoiceControlIntentParser.parse("अगला गाना"))
        assertEquals(VoiceControlIntent.NEXT_SONG, VoiceControlIntentParser.parse("agla gana chalao"))
        assertEquals(VoiceControlIntent.NEXT_SONG, VoiceControlIntentParser.parse("next song"))

        assertEquals(VoiceControlIntent.PREVIOUS_SONG, VoiceControlIntentParser.parse("पिछला गाना"))
        assertEquals(VoiceControlIntent.PREVIOUS_SONG, VoiceControlIntentParser.parse("pichhla gaana lagao"))
        assertEquals(VoiceControlIntent.PREVIOUS_SONG, VoiceControlIntentParser.parse("previous song"))
    }
}
