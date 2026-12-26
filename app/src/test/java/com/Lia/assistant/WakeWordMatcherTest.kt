package com.Lia.assistant

import com.Lia.assistant.voice.WakeWordMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeWordMatcherTest {

    @Test
    fun matchesHindiAndEnglishWakeVariants() {
        assertTrue(WakeWordMatcher.match("हे जोया").matched)
        assertTrue(WakeWordMatcher.match("हे ज़ोया, समय बताओ").matched)
        assertTrue(WakeWordMatcher.match("Hey Joya").matched)
        assertTrue(WakeWordMatcher.match("hey zoya what time is it").matched)
        assertTrue(WakeWordMatcher.match("सुनो जोया").matched)
        assertFalse(WakeWordMatcher.match("आज मौसम अच्छा है").matched)
    }

    @Test
    fun extractsTrailingCommandAfterWakePhrase() {
        val r = WakeWordMatcher.match("हे जोया, मम्मी को कॉल लगाओ")
        assertTrue(r.matched)
        assertEquals("मम्मी को कॉल लगाओ", r.trailingCommand)

        val en = WakeWordMatcher.match("Hey Joya open WhatsApp")
        assertTrue(en.matched)
        assertEquals("open whatsapp", en.trailingCommand)
    }

    @Test
    fun supportsCustomWakePhrase() {
        val r = WakeWordMatcher.match("नमस्ते साथी आज का प्लान बताओ", customPhrase = "नमस्ते साथी")
        assertTrue(r.matched)
        assertEquals("आज का प्लान बताओ", r.trailingCommand)
    }
}
