package com.Lia.assistant

import com.Lia.assistant.core.JoyaOperationalMode
import com.Lia.assistant.core.LayeredMemoryStore
import com.Lia.assistant.data.LanguagePreference
import com.Lia.assistant.data.Personality
import com.Lia.assistant.voice.ChatPromptBuilder
import com.Lia.assistant.voice.PersonalityPromptBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModesAndLayeredMemoryTest {

    @Test
    fun chatModeStrictlyDisablesExternalTools() {
        assertFalse(JoyaOperationalMode.CHAT.allowExternalTools)
        assertTrue(JoyaOperationalMode.WORK.allowExternalTools)
        assertTrue(JoyaOperationalMode.CODE.allowExternalTools)
        assertTrue(JoyaOperationalMode.LEARN.allowExternalTools)
        assertEquals(JoyaOperationalMode.WORK, JoyaOperationalMode.fromStored("unknown"))
        assertEquals(JoyaOperationalMode.CODE, JoyaOperationalMode.fromStored("code"))
    }

    @Test
    fun worldbookUpsertRefreshesOutdatedFactsInsteadOfDuplicating() {
        val initial = LayeredMemoryStore.upsertEntry(
            entries = emptyList(),
            keyword = "Coffee",
            fact = "Likes black coffee",
            category = "Preference",
            priority = 5,
            nowMs = 100L
        )
        val updated = LayeredMemoryStore.upsertEntry(
            entries = initial,
            keyword = "coffee",
            fact = "Switched to oat milk latte",
            category = "Preference",
            priority = 8,
            nowMs = 200L
        )
        assertEquals(1, updated.size)
        assertEquals("Switched to oat milk latte", updated.first().fact)
        assertEquals(8, updated.first().priority)
        assertEquals(200L, updated.first().updatedAtMs)
    }

    @Test
    fun matchRelevantEntriesRanksKeywordHitThenPriority() {
        val entries = listOf(
            LayeredMemoryStore.upsertEntry(emptyList(), "travel", "Likes hills", priority = 10, nowMs = 100L).first(),
            LayeredMemoryStore.upsertEntry(emptyList(), "kotlin", "Prefers Jetpack Compose", priority = 4, nowMs = 150L).first(),
            LayeredMemoryStore.upsertEntry(emptyList(), "music", "Loves lo-fi beats", priority = 9, nowMs = 200L).first()
        )
        val ranked = LayeredMemoryStore.matchRelevantEntries(entries, query = "help me with kotlin state", maxItems = 2)
        assertEquals(2, ranked.size)
        assertEquals("kotlin", ranked[0].keyword)
        assertEquals("travel", ranked[1].keyword)
    }

    @Test
    fun chatPromptBuilderReflectsModeRulesAndLayeredMemory() {
        val memoryBlock = LayeredMemoryStore.buildPromptContext(
            l1Summary = "U: Working on Android | A: Got it boss",
            entries = LayeredMemoryStore.upsertEntry(emptyList(), "name", "Address warmly as Boss", priority = 9),
            query = "name"
        )
        val chatPrompt = ChatPromptBuilder.build(
            personality = Personality.COMPANION,
            language = LanguagePreference.HINGLISH,
            assistantName = "Joya",
            userName = "Boss",
            operationalMode = JoyaOperationalMode.CHAT,
            layeredMemoryBlock = memoryBlock
        )
        assertTrue(chatPrompt.contains("Strict Chat Mode boundary"))
        assertTrue(chatPrompt.contains("*smiles*"))
        assertTrue(chatPrompt.contains("Address warmly as Boss"))
        assertFalse(chatPrompt.contains("get_battery_status"))

        val codePrompt = ChatPromptBuilder.build(
            personality = Personality.COMPANION,
            language = LanguagePreference.ENGLISH,
            operationalMode = JoyaOperationalMode.CODE
        )
        assertTrue(codePrompt.contains("explicit user confirmation"))

        val learnPrompt = ChatPromptBuilder.build(
            personality = Personality.COMPANION,
            language = LanguagePreference.ENGLISH,
            operationalMode = JoyaOperationalMode.LEARN
        )
        assertTrue(learnPrompt.contains("[[Topic]]"))
        assertTrue(learnPrompt.contains("practice exercises/quizzes"))
    }

    @Test
    fun voicePromptOmitsToolListInChatMode() {
        val chatVoicePrompt = PersonalityPromptBuilder.build(
            personality = Personality.COMPANION,
            language = LanguagePreference.HINDI,
            operationalMode = JoyaOperationalMode.CHAT
        )
        assertTrue(chatVoicePrompt.contains("Strict Chat Mode boundary"))
        assertFalse(chatVoicePrompt.contains("manage_notes_and_reminders"))
    }
}
