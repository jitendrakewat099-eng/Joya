package com.Lia.assistant

import com.Lia.assistant.core.AppThemeStudioStore
import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.Personality
import com.Lia.assistant.voice.PersonalityPromptBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppThemeStudioTest {

    @Test
    fun findByQueryMatchesHindiAndEnglishThemes() {
        val cases = mapOf(
            "लाल" to "red_deep_night",
            "नीला" to "blue_deep_night",
            "हरा" to "green_fresh",
            "सुनहरा" to "yellow_gold",
            "दिवाली" to "fest_diwali",
            "होली" to "fest_holi",
            "ईद" to "fest_eid",
            "क्रिसमस" to "fest_christmas",
            "तिरंगा" to "fest_independence",
            "बरसात" to "season_monsoon",
            "पेपर" to "reading_paper",
            "AMOLED" to "amoled_black"
        )
        cases.forEach { (query, expectedId) ->
            val found = AppThemeStudioStore.findByQuery(query)
            assertNotNull("Expected theme for query '$query'", found)
            assertEquals("Unexpected theme id for query '$query'", expectedId, found?.id)
        }
    }

    @Test
    fun contrastRatioChecksAndLowContrastWarning() {
        val blackWhite = AppThemeStudioStore.contrastRatio(0xFFFFFFFF, 0xFF000000)
        assertTrue("Expected white-on-black contrast >= 20, got $blackWhite", blackWhite >= 20.0)

        val sameColor = AppThemeStudioStore.contrastRatio(0xFF336699, 0xFF336699)
        assertEquals(1.0, sameColor, 0.01)

        val lowContrastPreset = AppThemeStudioStore.presetById("clean_white").copy(
            textPrimaryArgb = 0xFFCBD5E1,
            backgroundArgb = 0xFFFFFFFF
        )
        val warnings = AppThemeStudioStore.readabilityWarningsHindi(lowContrastPreset, hourIst = 12)
        assertTrue("Expected readability warning for < 4.5:1 contrast", warnings.any { it.contains("धुँधली") })
    }

    @Test
    fun previewAskOnceIncludesQuestionNightWarningAndColorBlindSymbols() {
        val brightDay = AppThemeStudioStore.presetById("clean_white")
        val nightPrompt = AppThemeStudioStore.previewAskOnceHindi(brightDay, hourIst = 23)
        assertTrue(nightPrompt.contains("क्या आप इसे लगाना चाहते हैं, हाँ या नहीं?"))
        assertTrue("Expected night brightness warning", nightPrompt.contains("रात में"))

        val xmas = AppThemeStudioStore.presetById("fest_christmas")
        val xmasPrompt = AppThemeStudioStore.previewAskOnceHindi(xmas, hourIst = 14)
        assertTrue(xmasPrompt.contains("क्या आप इसे लगाना चाहते हैं, हाँ या नहीं?"))
        assertTrue("Expected red-green symbol cue", xmasPrompt.contains("आकार/निशान"))
        assertTrue(xmasPrompt.contains(xmas.symbolHint))
    }

    @Test
    fun personalityPromptPreservesPriorSectionsAndAddsAppThemeStudioRules() {
        val prompt = PersonalityPromptBuilder.build(
            personality = Personality.NORMAL,
            language = LanguagePreference.HINDI
        )
        assertTrue(prompt.contains("0.1s latency"))
        assertTrue(prompt.contains("Extra behavior addendum"))
        assertTrue(prompt.contains("Third-layer always-on"))
        assertTrue(prompt.contains("Personal Message Assistant rules"))
        assertTrue(prompt.contains("Outer-Screen Look Studio rules"))
        assertTrue(prompt.contains("App Color & Theme Studio rules"))
        assertTrue(prompt.contains("preview_app_theme"))
        assertTrue(prompt.contains("apply_app_theme"))
        assertTrue(prompt.contains("undo_app_theme"))
        assertTrue(prompt.contains("reset_app_theme"))
    }
}
