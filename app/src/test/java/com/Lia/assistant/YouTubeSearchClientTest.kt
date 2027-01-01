package com.Lia.assistant

import com.Lia.assistant.action.YouTubeSearchClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeSearchClientTest {

    @Test
    fun buildSearchUrlTargetsYouTubeV3WithEncodedQuery() {
        val url = YouTubeSearchClient.buildSearchUrl("तुम ही हो Arijit Singh", "test_key_123")
        assertTrue(url.startsWith("https://www.googleapis.com/youtube/v3/search?"))
        assertTrue(url.contains("part=snippet"))
        assertTrue(url.contains("type=video"))
        assertTrue(url.contains("maxResults=1"))
        assertTrue(url.contains("key=test_key_123"))
        assertTrue(url.contains("Arijit+Singh"))
    }

    @Test
    fun extractFirstVideoMatchPicksFirstValidVideoId() {
        val sampleJson = """
            {
              "items": [
                { "id": { "kind": "youtube#channel", "channelId": "UC123" } },
                {
                  "id": { "kind": "youtube#video", "videoId": "Umqb9KENgmk" },
                  "snippet": {
                    "title": "Tum Hi Ho",
                    "channelTitle": "T-Series"
                  }
                }
              ]
            }
        """.trimIndent()

        val match = YouTubeSearchClient.extractFirstVideoMatch(sampleJson)
        assertNotNull(match)
        assertEquals("Umqb9KENgmk", match?.videoId)
        assertEquals("Tum Hi Ho", match?.title)
        assertEquals("T-Series", match?.channelTitle)
    }

    @Test
    fun extractFirstVideoMatchReturnsNullOnEmptyOrMalformedJson() {
        assertNull(YouTubeSearchClient.extractFirstVideoMatch("""{"items":[]}"""))
        assertNull(YouTubeSearchClient.extractFirstVideoMatch("not-json"))
    }
}
