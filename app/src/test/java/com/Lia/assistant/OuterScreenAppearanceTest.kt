package com.Lia.assistant

import com.Lia.assistant.core.OuterScreenAppearanceStore
import com.Lia.assistant.core.ResponseLengthPref
import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.Personality
import com.Lia.assistant.voice.PersonalityPromptBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OuterScreenAppearanceTest {

    @Test
    fun findsThemesByHindiAndEnglishNames() {
        assertEquals("red_royal", OuterScreenAppearanceStore.findPresetByQuery("लाल थीम")?.id)
        assertEquals("tricolor_india", OuterScreenAppearanceStore.findPresetByQuery("तिरंगा")?.id)
        assertEquals("festival_diwali", OuterScreenAppearanceStore.findPresetByQuery("diwali")?.id)
        assertEquals("oled_black", OuterScreenAppearanceStore.findPresetByQuery("oled")?.id)
        assertEquals("senior_clear", OuterScreenAppearanceStore.findPresetByQuery("बुज़ुर्ग")?.id)
        assertEquals("colorblind_safe", OuterScreenAppearanceStore.findPresetByQuery("colorblind")?.id)
        assertNotNull(OuterScreenAppearanceStore.findPresetByQuery("बरसात"))
    }

    @Test
    fun previewPromptAsksOnceAndWarnsWhenBrightAtNight() {
        val white = OuterScreenAppearanceStore.presetById("day_white")
        val dark = OuterScreenAppearanceStore.presetById("oled_black")

        assertTrue(OuterScreenAppearanceStore.isTooBrightForNight(white, 23))
        assertFalse(OuterScreenAppearanceStore.isTooBrightForNight(white, 13))
        assertFalse(OuterScreenAppearanceStore.isTooBrightForNight(dark, 23))

        val nightPrompt = OuterScreenAppearanceStore.previewQuestionHindi(white, isNightNow = true)
        assertTrue(nightPrompt.contains("क्या आप इसे लगाना चाहते हैं, हाँ या नहीं?"))
        assertTrue(nightPrompt.contains("तेज़"))
    }

    @Test
    fun autoRotateSkipsLastFiveDislikedAndForcesOledOnLowBattery() {
        val recent = listOf("red_royal", "blue_ocean", "green_emerald", "yellow_sun", "orange_marigold")
        val disliked = setOf("pink_lotus")
        val next = OuterScreenAppearanceStore.pickNextAutoRotateTheme(
            currentId = "night_indigo",
            recentIds = recent,
            favorites = emptySet(),
            disliked = disliked,
            lowBattery = false,
            seedIndex = 1
        )
        assertFalse(next.id in recent)
        assertNotEquals("night_indigo", next.id)
        assertNotEquals("pink_lotus", next.id)

        val lowBat = OuterScreenAppearanceStore.pickNextAutoRotateTheme(
            currentId = "day_white",
            recentIds = recent,
            favorites = setOf("festival_holi"),
            disliked = emptySet(),
            lowBattery = true,
            seedIndex = 0
        )
        assertEquals("oled_black", lowBat.id)
    }

    @Test
    fun promptIncludesOuterScreenRulesAndPreservesPriorGuarantees() {
        val prompt = PersonalityPromptBuilder.build(
            personality = Personality.NORMAL,
            language = LanguagePreference.HINDI,
            assistantName = "Joya",
            userName = "Jitendra",
            responseLength = ResponseLengthPref.NORMAL
        )
        assertTrue(prompt.contains("0.1s latency"))
        assertTrue(prompt.contains("Extra behavior addendum"))
        assertTrue(prompt.contains("Third-layer always-on"))
        assertTrue(prompt.contains("Personal Message Assistant rules"))
        assertTrue(prompt.contains("Outer-Screen Look Studio rules"))
        assertTrue(prompt.contains("preview_outer_theme"))
        assertTrue(prompt.contains("apply_outer_theme"))
        assertTrue(prompt.contains("undo_outer_theme"))
        assertTrue(prompt.contains("set_outer_auto_rotate"))
    }
}
