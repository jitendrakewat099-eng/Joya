package com.Lia.assistant

import com.Lia.assistant.core.ActionLogEntry
import com.Lia.assistant.core.CachedAnswerEntry
import com.Lia.assistant.core.ExpenseEntry
import com.Lia.assistant.core.JoyaActionLogAndMemory
import com.Lia.assistant.core.ShoppingAndExpenseStore
import com.Lia.assistant.core.ShoppingItem
import com.Lia.assistant.core.VoiceControlIntent
import com.Lia.assistant.core.VoiceControlIntentParser
import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.Personality
import com.Lia.assistant.voice.PersonalityPromptBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JoyaAddendumTest {

    @Test
    fun voiceControlParserHandlesNewAddendumCommandsAndFillers() {
        assertEquals(
            VoiceControlIntent.REPEAT_LAST_ACTION,
            VoiceControlIntentParser.parse("वही दोबारा")
        )
        assertEquals(
            VoiceControlIntent.WHAT_DID_YOU_HEAR,
            VoiceControlIntentParser.parse("तुमने क्या सुना")
        )
        assertEquals(
            VoiceControlIntent.CORRECTION_NO,
            VoiceControlIntentParser.parse("ग़लत!")
        )
        assertEquals(
            VoiceControlIntent.EMERGENCY_TRIGGER,
            VoiceControlIntentParser.parse("हादसा हो गया मदद करो")
        )
        assertTrue(VoiceControlIntentParser.isThinkingFiller("उम्म"))
        assertTrue(VoiceControlIntentParser.isThinkingFiller("मतलब"))
        assertTrue(VoiceControlIntentParser.isThinkingFiller("मैं सोच रहा था..."))
        assertFalse(VoiceControlIntentParser.isThinkingFiller("अलार्म लगा दो"))
    }

    @Test
    fun shoppingAndExpenseStoreAddsRemovesAndSummarizes() {
        var list = emptyList<ShoppingItem>()
        list = ShoppingAndExpenseStore.addShoppingItem(list, "दूध")
        list = ShoppingAndExpenseStore.addShoppingItem(list, "आटा")
        list = ShoppingAndExpenseStore.addShoppingItem(list, "चाय")
        list = ShoppingAndExpenseStore.addShoppingItem(list, "चीनी")
        list = ShoppingAndExpenseStore.addShoppingItem(list, "दूध") // duplicate ignored
        assertEquals(4, list.size)

        val summary = ShoppingAndExpenseStore.summarizeShoppingHindi(list, limit = 3)
        assertTrue(summary.contains("और 1 और चीज़ें"))

        list = ShoppingAndExpenseStore.removeShoppingItem(list, "आटा")
        assertEquals(3, list.size)

        var expenses = emptyList<ExpenseEntry>()
        expenses = ShoppingAndExpenseStore.addExpense(expenses, 120.0, "Auto", "2026-12-25", 1L)
        expenses = ShoppingAndExpenseStore.addExpense(expenses, 80.5, "Chai", "2026-12-25", 2L)
        expenses = ShoppingAndExpenseStore.addExpense(expenses, 50.0, "Old", "2026-12-24", 3L)
        assertEquals(200.5, ShoppingAndExpenseStore.totalForDate(expenses, "2026-12-25"), 0.001)
        assertEquals(250.5, ShoppingAndExpenseStore.totalAll(expenses), 0.001)
        assertEquals("₹120", ShoppingAndExpenseStore.formatRupees(120.0))
        assertEquals("₹80.50", ShoppingAndExpenseStore.formatRupees(80.5))
    }

    @Test
    fun actionLogCorrectionsCacheAndOneLineDiagnosticsWork() {
        var logs = emptyList<ActionLogEntry>()
        repeat(40) { i ->
            logs = JoyaActionLogAndMemory.appendActionLog(logs, "act_$i", "ok", i.toLong())
        }
        assertEquals(JoyaActionLogAndMemory.MAX_LOGS, logs.size)

        val corrections = JoyaActionLogAndMemory.upsertCorrection(emptyList(), "राहूल", "राहुल")
        assertEquals("कॉल राहुल को लगाओ", JoyaActionLogAndMemory.applyCorrections("कॉल राहूल को लगाओ", corrections))

        var cache = emptyList<CachedAnswerEntry>()
        cache = JoyaActionLogAndMemory.putCachedAnswer(cache, "राजधानी क्या है?", "नई दिल्ली।", 1L)
        assertEquals("नई दिल्ली।", JoyaActionLogAndMemory.findCachedAnswer(cache, "राजधानी क्या है"))
        assertNull(JoyaActionLogAndMemory.findCachedAnswer(cache, "कुछ और"))

        val line = JoyaActionLogAndMemory.formatSessionHealthLine(durationMs = 60L * 60_000L, disconnectCount = 2, isActive = true)
        assertTrue(line.contains("60 मि"))
        assertTrue(line.contains("2 बार"))
    }

    @Test
    fun promptBuilderRetainsOldRulesAndAddsExtraAddendum() {
        val prompt = PersonalityPromptBuilder.build(
            personality = Personality.NORMAL,
            language = LanguagePreference.HINDI,
            assistantName = "Joya",
            userName = "Jitendra"
        )
        assertTrue(prompt.contains("Extra behavior addendum"))
        assertTrue(prompt.contains("manage_shopping_list"))
        assertTrue(prompt.contains("log_daily_expense"))
        assertTrue(prompt.contains("तुमने क्या सुना"))
        assertTrue(prompt.contains("वही दोबारा"))
        assertTrue(prompt.contains("Driving Mode"))
        assertTrue(prompt.contains("500ms"))
    }
}
