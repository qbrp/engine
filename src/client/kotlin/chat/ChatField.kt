package org.lain.engine.client.chat

import org.lain.engine.chat.ChatChannelId
import org.lain.engine.chat.ChatPipeline
import org.lain.engine.chat.ChatPipelineId
import org.lain.engine.chat.MessageId
import org.lain.engine.client.GameSession
import org.lain.engine.player.PlayerId
import org.lain.engine.util.ObservableIndexedMap
import org.lain.engine.util.ObservableList
import org.lain.engine.util.ObservableMap
import org.lain.engine.util.SignalImpl
import org.lain.engine.util.atomicObservable
import org.lain.engine.util.text.EditableSpannedText
import org.lain.engine.util.text.Literal
import org.lain.engine.util.text.SpannedText
import kotlin.text.clear

class ChatField(
    private val gameSession: GameSession,
    pipelines: Map<ChatPipelineId, ChatPipeline> = emptyMap(),
    history: Collection<ChatHistoryEntry> = emptyList()
) {
    private val handler = gameSession.handler

    val pipelines = ObservableMap(pipelines)
    val messages = ObservableIndexedMap<MessageId, ChatMessage>()
    val channels = ObservableMap(SYSTEM_CHANNEL_ID to SYSTEM_CHANNEL)
    val tabRoll = mutableListOf<ChatPipeline>()
    val layoutInvalidated = SignalImpl<Unit>()
    val history = ChatHistory(this)

    val pipelineState = atomicObservable(pipelines.values.firstOrNull() ?: error("Chat pipelines not defined"))
    var pipeline by pipelineState

    val spyState = atomicObservable(false)
    var spy by spyState

    val messageDeduplicationRange = atomicObservable(4)

    val typingTracker = TypingTracker(
        onStartTyping = { handler.onChatStartTyping(pipeline.id) },
        onEndTyping = { handler.onChatEndTyping() },
    )

    val filters = ObservableList<MessageFilter>(
        SpyFilter(this)
    )

    fun isChannelHidden(id: ChatChannelId): Boolean = channels[id]?.hide ?: true

    fun toggleSpy() {
        spy = !spy
    }

    fun tick() {
        typingTracker.tick()
    }

    fun input(text: String) {
        history.buffer = text

        val endpoint = if (text.startsWith("/")) {
            TypingEndpoint.Command
        } else {
            TypingEndpoint.Pipeline(pipeline.id)
        }

        typingTracker.input(text, endpoint)
    }

    fun sendMessage(text: String) {
        history.append()
        handler.onChatInput(EditableSpannedText(text).immutable(), pipeline.id)
        typingTracker.endTyping()
    }

    fun addMessage(message: ChatMessage) {
        val channel = channels[message.channel] ?: error("Channel ${message.channel} not exists")

        val similar =  messages.toList()
            .takeLast(messageDeduplicationRange.value)
            .find { it.channel != SYSTEM_CHANNEL_ID && it.channel == channel.id && it.text == message.text }
        if (similar != null) {
            similar.repeat += 1
            return
        }

        messages[message.id] = message

        val authorId = message.player
        val mainPlayerId = gameSession.mainPlayer.id

        val visible = message.shouldDisplay(this)

        if (visible) {
            channel.markRead()
        } else if (message.passesFilters(this) && authorId != mainPlayerId) {
            channel.markUnread()
        }
    }

    fun deleteMessage(id: MessageId): ChatMessage? {
        val toDelete = messages[id] ?: return null
        if (toDelete.player == gameSession.mainPlayer.id) {
            gameSession.handler.onChatMessageDelete(id)
        }
        return messages.remove(id)
    }

    fun onMessageDeleted(id: MessageId, player: PlayerId): ChatMessage? {
        return messages.remove(id)
    }

    fun getMessage(id: MessageId): ChatMessage? = messages[id]

    fun clearMessages() {
        messages.clear()
    }

    fun rebuildLayout() {
        layoutInvalidated.notifyObservers(Unit)
    }
}
