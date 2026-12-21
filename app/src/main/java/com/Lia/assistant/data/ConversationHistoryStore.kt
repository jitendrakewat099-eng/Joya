package com.Lia.assistant.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

object ConversationHistoryStore {
    private const val MAX_CONVERSATIONS = 40
    private const val MAX_MESSAGES_PER_CONV = 80

    fun load(context: Context): List<ConversationRecord> {
        val raw = NovaPreferences.getString(context, NovaPreferences.Keys.CONVERSATIONS_JSON, "")
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val msgsArr = obj.optJSONArray("messages") ?: JSONArray()
                    val messages = buildList {
                        for (j in 0 until msgsArr.length()) {
                            val m = msgsArr.optJSONObject(j) ?: continue
                            add(
                                ChatMessage(
                                    id = m.optString("id"),
                                    text = m.optString("text"),
                                    isUser = m.optBoolean("isUser"),
                                    isError = m.optBoolean("isError"),
                                    isForgeLaunch = m.optBoolean("isForgeLaunch"),
                                    timestampMs = m.optLong("timestampMs")
                                )
                            )
                        }
                    }
                    add(
                        ConversationRecord(
                            id = obj.optString("id"),
                            title = obj.optString("title", "Conversation"),
                            preview = obj.optString("preview", ""),
                            updatedAtMs = obj.optLong("updatedAtMs"),
                            mode = obj.optString("mode", "CHAT"),
                            messages = messages
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun save(context: Context, list: List<ConversationRecord>) {
        val arr = JSONArray()
        list.take(MAX_CONVERSATIONS).forEach { record ->
            val obj = JSONObject()
            obj.put("id", record.id)
            obj.put("title", record.title)
            obj.put("preview", record.preview)
            obj.put("updatedAtMs", record.updatedAtMs)
            obj.put("mode", record.mode)
            val msgsArr = JSONArray()
            record.messages.takeLast(MAX_MESSAGES_PER_CONV).forEach { m ->
                val mo = JSONObject()
                mo.put("id", m.id)
                mo.put("text", m.text)
                mo.put("isUser", m.isUser)
                mo.put("isError", m.isError)
                mo.put("isForgeLaunch", m.isForgeLaunch)
                mo.put("timestampMs", m.timestampMs)
                msgsArr.put(mo)
            }
            obj.put("messages", msgsArr)
            arr.put(obj)
        }
        NovaPreferences.putString(context, NovaPreferences.Keys.CONVERSATIONS_JSON, arr.toString())
    }
}
