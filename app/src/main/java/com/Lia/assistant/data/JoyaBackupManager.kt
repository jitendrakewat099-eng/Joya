package com.Lia.assistant.data

import android.content.Context
import com.Lia.assistant.core.LifeHubStore
import com.Lia.assistant.core.LongTermMemoryStore
import com.Lia.assistant.core.MemoryCategory
import com.Lia.assistant.core.MemoryEntry
import com.Lia.assistant.core.UserDoNotRulesStore
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class BackupContact(
    val id: String,
    val name: String,
    val relation: String,
    val birthday: String,
    val note: String
)

data class BackupNote(
    val id: String,
    val title: String,
    val content: String,
    val tag: String
)

data class BackupPayload(
    val schemaVersion: Int = JoyaBackupManager.SCHEMA_VERSION,
    val assistantName: String = AssistantBrand.NAME,
    val exportedAtMs: Long = System.currentTimeMillis(),
    val memories: List<MemoryEntry> = emptyList(),
    val rules: List<String> = emptyList(),
    val notes: List<BackupNote> = emptyList(),
    val conversations: List<ConversationRecord> = emptyList(),
    val contacts: List<BackupContact> = emptyList()
)

data class BackupCounts(
    val memories: Int,
    val conversations: Int,
    val contacts: Int
)

data class BackupRestoreSummary(
    val addedMemories: Int,
    val addedRules: Int,
    val addedNotes: Int,
    val addedConversations: Int,
    val addedContacts: Int
) {
    val totalAdded: Int
        get() = addedMemories + addedRules + addedNotes + addedConversations + addedContacts
}

/**
 * Pure local backup & idempotent merge-only restore engine for Joya.
 * Intentionally excludes API keys, licences, voice prints, and passwords.
 */
object JoyaBackupManager {
    const val SCHEMA_VERSION = 1
    const val SCHEMA_ID = "joya_backup_v1"

    private val FORBIDDEN_SECRET_KEYS = setOf(
        "api_key", "apikey", "gemini_api_key", "youtube_api_key",
        "youtube_api_key_enc", "youtube_api_key_iv",
        "license", "licence", "access_key", "password", "pin",
        "token", "secret", "voice_print", "voiceprint"
    )

    fun counts(context: Context, appState: NovaAppState): BackupCounts {
        val memCount = LongTermMemoryStore.load(context).size +
            UserDoNotRulesStore.load(context).size +
            LifeHubStore.loadNotes(context).size
        val convCount = appState.conversations.size
        val contactCount = LifeHubStore.loadPeople(context).size +
            if (appState.emergencyContactNumber.isNotBlank()) 1 else 0
        return BackupCounts(
            memories = memCount,
            conversations = convCount,
            contacts = contactCount
        )
    }

    fun buildPayload(context: Context, appState: NovaAppState, nowMs: Long = System.currentTimeMillis()): BackupPayload {
        val memories = LongTermMemoryStore.load(context)
        val rules = UserDoNotRulesStore.load(context)
        val notes = LifeHubStore.loadNotes(context).map {
            BackupNote(id = it.id, title = it.title, content = it.content, tag = it.tagColor)
        }
        val contacts = buildList {
            LifeHubStore.loadPeople(context).forEach {
                add(BackupContact(it.id, it.name, it.relation, it.birthday, it.note))
            }
            if (appState.emergencyContactNumber.isNotBlank()) {
                val emName = appState.emergencyContactName.ifBlank { "SOS Contact" }
                add(
                    BackupContact(
                        id = "sos_primary",
                        name = emName,
                        relation = "SOS",
                        birthday = "",
                        note = appState.emergencyContactNumber
                    )
                )
            }
        }
        return BackupPayload(
            schemaVersion = SCHEMA_VERSION,
            assistantName = appState.assistantName.ifBlank { AssistantBrand.NAME },
            exportedAtMs = nowMs,
            memories = memories,
            rules = rules,
            notes = notes,
            conversations = appState.conversations,
            contacts = contacts
        )
    }

    fun exportToJson(context: Context, appState: NovaAppState): String =
        serialize(buildPayload(context, appState))

    fun serialize(payload: BackupPayload): String {
        val root = JSONObject()
        root.put("schema", SCHEMA_ID)
        root.put("schema_version", payload.schemaVersion)
        root.put("assistant_name", payload.assistantName)
        root.put("exported_at_ms", payload.exportedAtMs)

        val memArr = JSONArray()
        payload.memories.forEach { m ->
            memArr.put(
                JSONObject()
                    .put("id", m.id)
                    .put("content", m.content)
                    .put("category", m.category.name)
                    .put("created_at_ms", m.createdAtMs)
            )
        }
        root.put("memories", memArr)

        val rulesArr = JSONArray()
        payload.rules.forEach { rulesArr.put(it) }
        root.put("rules", rulesArr)

        val notesArr = JSONArray()
        payload.notes.forEach { n ->
            notesArr.put(
                JSONObject()
                    .put("id", n.id)
                    .put("title", n.title)
                    .put("content", n.content)
                    .put("tag", n.tag)
            )
        }
        root.put("notes", notesArr)

        val convArr = JSONArray()
        payload.conversations.forEach { conv ->
            val msgs = JSONArray()
            conv.messages.forEach { msg ->
                msgs.put(
                    JSONObject()
                        .put("id", msg.id)
                        .put("text", msg.text)
                        .put("isUser", msg.isUser)
                        .put("isError", msg.isError)
                        .put("isForgeLaunch", msg.isForgeLaunch)
                        .put("timestampMs", msg.timestampMs)
                )
            }
            convArr.put(
                JSONObject()
                    .put("id", conv.id)
                    .put("title", conv.title)
                    .put("preview", conv.preview)
                    .put("updatedAtMs", conv.updatedAtMs)
                    .put("mode", conv.mode)
                    .put("messages", msgs)
            )
        }
        root.put("conversations", convArr)

        val contactsArr = JSONArray()
        payload.contacts.forEach { c ->
            contactsArr.put(
                JSONObject()
                    .put("id", c.id)
                    .put("name", c.name)
                    .put("relation", c.relation)
                    .put("birthday", c.birthday)
                    .put("note", c.note)
            )
        }
        root.put("contacts", contactsArr)

        return root.toString(2)
    }

    fun parse(rawJson: String): Result<BackupPayload> = runCatching {
        require(rawJson.isNotBlank()) { "Backup file khaali hai." }
        val root = JSONObject(rawJson)
        val schema = root.optString("schema")
        if (schema.isNotBlank() && schema != SCHEMA_ID) {
            error("Ye valid Joya backup file nahi hai.")
        }

        // Ignore any forbidden secret fields even if manually injected into a file
        val keys = root.keys()
        val forbiddenPresent = mutableListOf<String>()
        while (keys.hasNext()) {
            val k = keys.next()
            if (k.lowercase(Locale.ROOT) in FORBIDDEN_SECRET_KEYS) {
                forbiddenPresent.add(k)
            }
        }
        forbiddenPresent.forEach { root.remove(it) }

        val memories = buildList {
            val arr = root.optJSONArray("memories") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val content = o.optString("content").trim()
                if (content.isEmpty()) continue
                add(
                    MemoryEntry(
                        id = o.optString("id").ifBlank { "mem_import_$i" },
                        content = content.take(280),
                        category = MemoryCategory.fromStored(o.optString("category")),
                        createdAtMs = o.optLong("created_at_ms", 0L)
                    )
                )
            }
        }

        val rules = buildList {
            val arr = root.optJSONArray("rules") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val r = arr.optString(i).trim()
                if (r.isNotEmpty()) add(r.take(120))
            }
        }

        val notes = buildList {
            val arr = root.optJSONArray("notes") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val content = o.optString("content").trim()
                if (content.isEmpty()) continue
                add(
                    BackupNote(
                        id = o.optString("id").ifBlank { "note_import_$i" },
                        title = o.optString("title").trim().ifBlank { content.take(24) },
                        content = content,
                        tag = o.optString("tag", "सामान्य").ifBlank { "सामान्य" }
                    )
                )
            }
        }

        val conversations = buildList {
            val arr = root.optJSONArray("conversations") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id").trim()
                if (id.isEmpty()) continue
                val msgsArr = o.optJSONArray("messages") ?: JSONArray()
                val messages = buildList {
                    for (j in 0 until msgsArr.length()) {
                        val m = msgsArr.optJSONObject(j) ?: continue
                        val text = m.optString("text")
                        if (text.isEmpty()) continue
                        add(
                            ChatMessage(
                                id = m.optString("id").ifBlank { "${id}_m_$j" },
                                text = text,
                                isUser = m.optBoolean("isUser"),
                                isError = m.optBoolean("isError"),
                                isForgeLaunch = m.optBoolean("isForgeLaunch"),
                                timestampMs = m.optLong("timestampMs", 0L)
                            )
                        )
                    }
                }
                add(
                    ConversationRecord(
                        id = id,
                        title = o.optString("title", "Conversation"),
                        preview = o.optString("preview", messages.lastOrNull()?.text.orEmpty().take(72)),
                        updatedAtMs = o.optLong("updatedAtMs", 0L),
                        mode = o.optString("mode", "CHAT"),
                        messages = messages
                    )
                )
            }
        }

        val contacts = buildList {
            val arr = root.optJSONArray("contacts") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val name = o.optString("name").trim()
                if (name.isEmpty()) continue
                add(
                    BackupContact(
                        id = o.optString("id").ifBlank { "contact_import_$i" },
                        name = name,
                        relation = o.optString("relation"),
                        birthday = o.optString("birthday"),
                        note = o.optString("note")
                    )
                )
            }
        }

        BackupPayload(
            schemaVersion = root.optInt("schema_version", SCHEMA_VERSION),
            assistantName = root.optString("assistant_name", AssistantBrand.NAME).ifBlank { AssistantBrand.NAME },
            exportedAtMs = root.optLong("exported_at_ms", 0L),
            memories = memories,
            rules = rules,
            notes = notes,
            conversations = conversations,
            contacts = contacts
        )
    }

    /**
     * Pure idempotent merge helper (no deletes; duplicate entries are skipped).
     */
    fun mergePayloads(
        existing: BackupPayload,
        incoming: BackupPayload
    ): Pair<BackupPayload, BackupRestoreSummary> {
        val existingMemKeys = existing.memories.mapTo(mutableSetOf()) { norm(it.content) }
        val newMemories = incoming.memories.filter { m ->
            val key = norm(m.content)
            key.isNotEmpty() && existingMemKeys.add(key)
        }

        val existingRuleKeys = existing.rules.mapTo(mutableSetOf()) { norm(it) }
        val newRules = incoming.rules.filter { r ->
            val key = norm(r)
            key.isNotEmpty() && existingRuleKeys.add(key)
        }

        val existingNoteKeys = existing.notes.mapTo(mutableSetOf()) { "${norm(it.title)}|${norm(it.content)}" }
        val newNotes = incoming.notes.filter { n ->
            val key = "${norm(n.title)}|${norm(n.content)}"
            existingNoteKeys.add(key)
        }

        val existingConvIds = existing.conversations.mapTo(mutableSetOf()) { it.id }
        val newConvs = incoming.conversations.filter { c ->
            c.id.isNotBlank() && existingConvIds.add(c.id)
        }

        val existingContactNames = existing.contacts.mapTo(mutableSetOf()) { norm(it.name) }
        val newContacts = incoming.contacts.filter { c ->
            val key = norm(c.name)
            key.isNotEmpty() && existingContactNames.add(key)
        }

        val merged = existing.copy(
            memories = newMemories + existing.memories,
            rules = newRules + existing.rules,
            notes = newNotes + existing.notes,
            conversations = newConvs + existing.conversations,
            contacts = newContacts + existing.contacts
        )
        val summary = BackupRestoreSummary(
            addedMemories = newMemories.size,
            addedRules = newRules.size,
            addedNotes = newNotes.size,
            addedConversations = newConvs.size,
            addedContacts = newContacts.size
        )
        return merged to summary
    }

    /**
     * Imports a JSON backup file into local device storage using merge-only semantics.
     */
    fun importFromJson(
        context: Context,
        appState: NovaAppState,
        rawJson: String
    ): Result<BackupRestoreSummary> = parse(rawJson).map { incoming ->
        val existing = buildPayload(context, appState)
        val (_, summary) = mergePayloads(existing, incoming)

        val existingMemKeys = existing.memories.mapTo(mutableSetOf()) { norm(it.content) }
        incoming.memories.forEach { m ->
            if (existingMemKeys.add(norm(m.content))) {
                LongTermMemoryStore.add(context, m.content, m.category, m.createdAtMs.takeIf { it > 0L } ?: System.currentTimeMillis())
            }
        }

        val existingRuleKeys = existing.rules.mapTo(mutableSetOf()) { norm(it) }
        incoming.rules.forEach { r ->
            if (existingRuleKeys.add(norm(r))) {
                UserDoNotRulesStore.save(context, r)
            }
        }

        val existingNoteKeys = existing.notes.mapTo(mutableSetOf()) { "${norm(it.title)}|${norm(it.content)}" }
        incoming.notes.forEach { n ->
            if (existingNoteKeys.add("${norm(n.title)}|${norm(n.content)}")) {
                LifeHubStore.addNote(context, n.title, n.content, n.tag)
            }
        }

        val existingConvIds = existing.conversations.mapTo(mutableSetOf()) { it.id }
        incoming.conversations.forEach { conv ->
            if (existingConvIds.add(conv.id)) {
                appState.applyUpsertConversation(conv)
            }
        }

        val existingContactNames = existing.contacts.mapTo(mutableSetOf()) { norm(it.name) }
        incoming.contacts.forEach { c ->
            if (c.id == "sos_primary" && appState.emergencyContactNumber.isBlank() && c.note.isNotBlank()) {
                appState.applyEmergencySettings(appState.emergencyKeyword, c.name, c.note)
                existingContactNames.add(norm(c.name))
            } else if (existingContactNames.add(norm(c.name))) {
                LifeHubStore.savePerson(context, c.name, c.relation, c.birthday, c.note)
            }
        }

        summary
    }

    private fun norm(raw: String): String = raw.trim().lowercase(Locale.ROOT)
}
