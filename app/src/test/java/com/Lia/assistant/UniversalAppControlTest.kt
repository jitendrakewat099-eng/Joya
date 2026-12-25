package com.Lia.assistant

import com.Lia.assistant.core.UniversalAppControlStore
import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.Personality
import com.Lia.assistant.voice.PersonalityPromptBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class UniversalAppControlTest {

    @Before
    fun setUp() {
        UniversalAppControlStore.resetRateLimitsForTest()
    }

    @Test
    fun inferLikelyAppForTaskMatchesHindiTasks() {
        assertEquals("WhatsApp", UniversalAppControlStore.inferLikelyAppForTask("फ़ोटो भेजो").appLabel)
        assertTrue(UniversalAppControlStore.inferLikelyAppForTask("गाना चलाओ").appLabel.contains("Spotify"))
        assertEquals("Gmail", UniversalAppControlStore.inferLikelyAppForTask("ईमेल लिखो").appLabel)
        assertEquals("Uber / Ola", UniversalAppControlStore.inferLikelyAppForTask("कैब बुक करो").appLabel)
        assertEquals("Swiggy / Zomato", UniversalAppControlStore.inferLikelyAppForTask("खाना मँगवाओ").appLabel)
        assertEquals("Google Maps", UniversalAppControlStore.inferLikelyAppForTask("नक़्शा खोलो").appLabel)
    }

    @Test
    fun isSensitiveScreenTextFlagsAuthPaymentAndPermissions() {
        assertTrue(UniversalAppControlStore.isSensitiveScreenText("Enter OTP sent to phone"))
        assertTrue(UniversalAppControlStore.isSensitiveScreenText("Two-Factor Authentication required"))
        assertTrue(UniversalAppControlStore.isSensitiveScreenText("Complete CAPTCHA verification"))
        assertTrue(UniversalAppControlStore.isSensitiveScreenText("Allow camera permission while using the app"))
        assertTrue(UniversalAppControlStore.isSensitiveScreenText("अपना पासवर्ड डालें"))
        assertFalse(UniversalAppControlStore.isSensitiveScreenText("Latest photos feed from friends"))
        assertFalse(UniversalAppControlStore.isSensitiveScreenText("Allow comments on post"))
    }

    @Test
    fun detectUnsafeMessageHindiWarnsOnScamsAndAllowsNormalChat() {
        assertNotNull(UniversalAppControlStore.detectUnsafeMessageHindi("Urgent transfer Rs 5000 or send OTP"))
        assertNotNull(UniversalAppControlStore.detectUnsafeMessageHindi("आपका खाता बंद हो जाएगा, इस लिंक bit.ly पर क्लिक करें"))
        assertNotNull(UniversalAppControlStore.detectUnsafeMessageHindi("तुम्हें धमकी दे रहा हूँ"))
        assertNull(UniversalAppControlStore.detectUnsafeMessageHindi("नमस्ते कैसे हो"))
    }

    @Test
    fun canPerformBulkActionEnforcesHourlyLikeLimit() {
        val now = 1_000_000L
        repeat(UniversalAppControlStore.MAX_LIKES_PER_HOUR) { idx ->
            val (allowed, msg) = UniversalAppControlStore.canPerformBulkAction("like", now + idx * 1000L)
            assertTrue("Expected like #${idx + 1} to be allowed, got: $msg", allowed)
        }
        val (blocked, reason) = UniversalAppControlStore.canPerformBulkAction("like", now + 20_000L)
        assertFalse(blocked)
        assertTrue(reason.isNotBlank())
    }

    @Test
    fun promptBuilderRetainsAllNineRuleSectionsAndUniversalTools() {
        val prompt = PersonalityPromptBuilder.build(
            personality = Personality.FRIENDLY,
            language = LanguagePreference.HINDI
        )
        val requiredMarkers = listOf(
            "0.1s latency",
            "Extra behavior addendum",
            "Third-layer always-on",
            "Personal Message Assistant rules",
            "Outer-Screen Look Studio rules",
            "App Color & Theme Studio rules",
            "Phone App Manager Assistant rules",
            "Call Features & Answer-For-Me rules",
            "Universal App Control rules",
            "route_task_to_app",
            "check_app_action_safety",
            "manage_app_control_settings",
            "open_media_or_draft_email"
        )
        requiredMarkers.forEach { marker ->
            assertTrue("Missing prompt marker: $marker", prompt.contains(marker))
        }
    }
}
