package com.Lia.assistant

import com.Lia.assistant.core.LifeHubStore
import com.Lia.assistant.core.LifeMode
import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.Personality
import com.Lia.assistant.voice.PersonalityPromptBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LifeHubTest {

    @Test
    fun shoppingAndExpenseAutoCategorizationWorkInHindi() {
        assertEquals("सब्ज़ी", LifeHubStore.categorizeShopItem("आलू टमाटर"))
        assertEquals("डेयरी", LifeHubStore.categorizeShopItem("दूध"))
        assertEquals("दवा", LifeHubStore.categorizeShopItem("बुखार की गोली"))
        assertEquals("राशन", LifeHubStore.categorizeShopItem("आटा और दाल"))
        assertEquals("खाना", LifeHubStore.categorizeExpense("चाय"))
        assertEquals("सफ़र", LifeHubStore.categorizeExpense("ऑटो किराया"))
        assertEquals("बिल", LifeHubStore.categorizeExpense("बिजली बिल"))
    }

    @Test
    fun cookingScalingSubstitutionsAndRecipesWork() {
        assertEquals(2.0, LifeHubStore.scaleAmountForServings(4.0, 4, 2), 0.01)
        assertEquals(1.5, LifeHubStore.scaleAmountForServings(1.0, 2, 3), 0.01)
        assertTrue(LifeHubStore.suggestSubstituteHindi("दही").contains("नींबू"))
        val fasting = LifeHubStore.suggestQuickRecipesHindi("आलू", dietPref = "उपवास")
        assertTrue(fasting.any { it.contains("साबूदाना") || it.contains("उपवास") })
    }

    @Test
    fun billSplitInterestPercentAndModesWork() {
        assertEquals(250.0, LifeHubStore.splitBillPerPerson(1000.0, 4), 0.01)
        assertEquals(100.0, LifeHubStore.simpleInterest(1000.0, 5.0, 2.0), 0.01)
        assertEquals(180.0, LifeHubStore.percentOf(1000.0, 18.0), 0.01)
        assertEquals(LifeMode.DRIVING, LifeMode.fromQuery("ड्राइविंग मोड"))
        assertEquals(LifeMode.MEETING, LifeMode.fromQuery("मीटिंग"))
        assertEquals(LifeMode.SICK, LifeMode.fromQuery("बीमारी"))
        assertEquals(LifeMode.GUEST, LifeMode.fromQuery("मेहमान"))
    }

    @Test
    fun promptBuilderRetainsAllElevenRuleSectionsAndLifeHubTools() {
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
            "Network & Touch Control rules",
            "Life Hub rules",
            "manage_notes_and_reminders",
            "manage_home_and_shopping",
            "manage_money_and_udhar",
            "manage_cooking_travel_health",
            "manage_modes_people_work"
        )
        requiredMarkers.forEach { marker ->
            assertTrue("Missing prompt marker: $marker", prompt.contains(marker))
        }
    }
}
