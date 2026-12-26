package com.Lia.assistant.data

import com.Lia.assistant.core.MemoryCategory
import com.Lia.assistant.core.MemoryEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JoyaBackupManagerTest {

    @Test
    fun serialize_excludesSecretsAndRoundTrips() {
        val payload = BackupPayload(
            assistantName = "Joya",
            exportedAtMs = 1_700_000_000_000L,
            memories = listOf(MemoryEntry("m1", "Jitendra likes short Hindi replies", MemoryCategory.PREFERENCE, 100L)),
            rules = listOf("Never ask Aap kaun"),
            notes = listOf(BackupNote("n1", "Plan", "Finish reels", "kaam")),
            conversations = listOf(
                ConversationRecord(
                    id = "c1",
                    title = "Greeting",
                    preview = "Namaste",
                    updatedAtMs = 200L,
                    mode = "CHAT",
                    messages = listOf(ChatMessage(id = "msg1", text = "Namaste", isUser = true, timestampMs = 200L))
                )
            ),
            contacts = listOf(BackupContact("p1", "Mummy", "Family", "", "Call daily"))
        )

        val json = JoyaBackupManager.serialize(payload)
        assertFalse(json.contains("api_key", ignoreCase = true))
        assertFalse(json.contains("password", ignoreCase = true))
        assertFalse(json.contains("licence", ignoreCase = true))
        assertTrue(json.contains("joya_backup_v1"))

        val parsed = JoyaBackupManager.parse(json).getOrThrow()
        assertEquals(1, parsed.memories.size)
        assertEquals(1, parsed.rules.size)
        assertEquals(1, parsed.notes.size)
        assertEquals(1, parsed.conversations.size)
        assertEquals(1, parsed.contacts.size)
    }

    @Test
    fun mergePayloads_isMergeOnlyAndIdempotent() {
        val existing = BackupPayload(
            memories = listOf(MemoryEntry("m1", "Tea without sugar", MemoryCategory.PREFERENCE, 1L)),
            rules = listOf("Speak short sentences"),
            contacts = listOf(BackupContact("p1", "Papa", "Family", "", ""))
        )
        val incoming = BackupPayload(
            memories = listOf(
                MemoryEntry("m1_dup", "tea without sugar", MemoryCategory.PREFERENCE, 2L),
                MemoryEntry("m2", "Works late at night", MemoryCategory.FACT, 3L)
            ),
            rules = listOf("Speak short sentences", "Always use Hindi"),
            conversations = listOf(
                ConversationRecord("conv_1", "Hello", "Hi", 10L, "CHAT", emptyList())
            ),
            contacts = listOf(
                BackupContact("p1_dup", "papa", "Family", "", ""),
                BackupContact("p2", "Mummy", "Family", "", "")
            )
        )

        val (afterFirst, summary1) = JoyaBackupManager.mergePayloads(existing, incoming)
        assertEquals(1, summary1.addedMemories)
        assertEquals(1, summary1.addedRules)
        assertEquals(1, summary1.addedConversations)
        assertEquals(1, summary1.addedContacts)
        assertEquals(2, afterFirst.memories.size)
        assertEquals(2, afterFirst.rules.size)
        assertEquals(2, afterFirst.contacts.size)

        // Importing the same backup a second time must change nothing
        val (afterSecond, summary2) = JoyaBackupManager.mergePayloads(afterFirst, incoming)
        assertEquals(0, summary2.totalAdded)
        assertEquals(afterFirst.memories.size, afterSecond.memories.size)
        assertEquals(afterFirst.conversations.size, afterSecond.conversations.size)
        assertEquals(afterFirst.contacts.size, afterSecond.contacts.size)
    }
}
