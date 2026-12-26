package org.lain.engine.client.chat

import kotlinx.serialization.Serializable
import org.lain.engine.chat.ChatPipelineId
import org.lain.engine.util.ObservableList

class ChatHistory(
    val chat: ChatField,
    val entries: ObservableList<ChatHistoryEntry> = ObservableList(),
    var buffer: String = "",
) {
    private val maxSize = 600
    var position: Int = entries.size
        private set

    fun resetPosition() {
        position = entries.size
    }

    fun append() {
        if (buffer.isEmpty() || buffer == entries.lastOrNull()?.text) return
        val isCommand = buffer.startsWith("/")
        entries.add(ChatHistoryEntry(chat.pipeline.id.takeIf { !isCommand }, buffer))
        if (entries.size > maxSize) entries.removeFirst()
        resetPosition()
    }

    fun move(i: Int): ChatHistoryEntry? {
        val newPosition = (position + i).coerceIn(0, entries.size)
        if (newPosition == position) return null
        position = newPosition
        return if (newPosition == entries.size) {
            ChatHistoryEntry(chat.pipeline.id, buffer)
        } else {
            entries.get(position)
        }
    }
}

@Serializable
data class ChatHistoryEntry(
    val pipeline: ChatPipelineId?,
    val text: String
)