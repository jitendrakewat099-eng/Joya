package com.Lia.assistant.voice

class ToolCallDeduplicator(private val maxSize: Int = 128) {
    private val seen = LinkedHashSet<String>()

    @Synchronized
    fun shouldProcess(callId: String): Boolean {
        val id = callId.trim()
        if (id.isEmpty()) return true
        if (seen.contains(id)) return false
        seen.add(id)
        while (seen.size > maxSize) {
            val iterator = seen.iterator()
            if (iterator.hasNext()) {
                iterator.next()
                iterator.remove()
            }
        }
        return true
    }

    @Synchronized
    fun clear() {
        seen.clear()
    }
}
