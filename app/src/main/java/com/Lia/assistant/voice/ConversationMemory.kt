package com.Lia.assistant.voice

class ConversationMemory(
    private val maxTurns: Int = 12,
    private val maxRecapChars: Int = 1600
) {
    enum class Role { USER, ASSISTANT }
    data class Turn(val role: Role, val text: String)

    private val turns = ArrayDeque<Turn>()

    @Synchronized
    fun add(role: Role, text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        if (turns.isNotEmpty() && turns.last().role == role) {
            val merged = (turns.removeLast().text + " " + clean).trim()
            turns.addLast(Turn(role, merged))
        } else {
            turns.addLast(Turn(role, clean))
        }
        while (turns.size > maxTurns) {
            turns.removeFirst()
        }
    }

    @Synchronized
    fun snapshot(): List<Turn> = turns.toList()

    @Synchronized
    fun isEmpty(): Boolean = turns.isEmpty()

    @Synchronized
    fun clear() {
        turns.clear()
    }

    @Synchronized
    fun recap(): String? {
        if (turns.isEmpty()) return null
        val rendered = turns.joinToString("\n") { turn ->
            val label = if (turn.role == Role.USER) "User" else "You"
            "$label: ${turn.text}"
        }
        return if (rendered.length <= maxRecapChars) {
            rendered
        } else {
            rendered.takeLast(maxRecapChars).trimStart()
        }
    }
}
