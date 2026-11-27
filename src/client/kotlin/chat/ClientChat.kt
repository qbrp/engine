package org.lain.engine.client.chat

import org.lain.engine.chat.ChatPipeline
import org.lain.engine.chat.ChatPipelineId
import org.lain.engine.chat.MessageId
import org.lain.engine.client.EngineClient
import org.lain.engine.client.GameSession
import org.lain.engine.client.render.showAllhearNotification
import org.lain.engine.client.render.showSpyNotification
import org.lain.engine.client.render.showTrackMessageTypingNotification
import org.lain.engine.client.render.ui.chat.ChatField
import org.lain.engine.client.render.ui.chat.ChatState
import org.lain.engine.util.text.Literal

class ClientChat(
    val gameSession: GameSession,
    var pipelines: Map<ChatPipelineId, ChatPipeline>
) : ChatState {
    val client: EngineClient
        get() = gameSession.client

    var defaultPipeline = pipelines.values.firstOrNull { it.default } ?: error("Default chat pipeline not stated")
        private set
    var pipeline: ChatPipeline = defaultPipeline

    private var charTypeTimer = 0
    private var typingPipeline: ChatPipelineId? = null

    override val chatBar: ChatBar = ChatBar(this)
    val hud by lazy { ChatField(gameSession) }
    val typingPlayers = TypingPlayers(gameSession)
    val history = ChatHistory(this, gameSession.serverPlayState.chatHistory.toMutableList())
    val tabRoll = mutableListOf<ChatPipeline>()
    var lastTabRollIdx = 0

    override var spy: Boolean = false
        set(value) {
            field = value
            client.showSpyNotification(value)
        }

    override var allhear: Boolean = false
        set(value) {
            field = value
            hud.invalidateMessages()
            client.showAllhearNotification(value)
        }

    var trackMessageTyping: Boolean = true
        set(value) {
            field = value
            if (!value) endTyping()
            client.showTrackMessageTypingNotification(value)
        }

    override val tick: Long
        get() = gameSession.ticks

    fun toggleSpy() {
        spy = !spy
    }

    fun toggleAllhear() {
        allhear = !allhear
    }

    fun toggleTypingIndicator() {
        trackMessageTyping = !trackMessageTyping
    }

    private val messagesMap: MutableMap<MessageId, ClientMessage> = mutableMapOf()
    val messages
        get() = messagesMap.values

    fun endTyping() {
        charTypeTimer = 0
        typingPipeline = null
        gameSession.handler.onChatEndTyping()
    }

    fun onTextInput(input: String) {
        history.buffer = input

        if (input.isEmpty() || input.startsWith("/")) {
            endTyping()
            return
        }

        if (trackMessageTyping) {
            charTypeTimer = (charTypeTimer + 20).coerceAtMost(120)
            if (charTypeTimer > 20 && input.count() > 4) {
                if (typingPipeline != pipeline.id) {
                    typingPipeline = pipeline.id
                    gameSession.handler.onChatStartTyping(pipeline.id)
                }
            }
        }
    }

    fun tick() {
        hud.tick()
        charTypeTimer = (charTypeTimer - 1).coerceAtLeast(0)
        if (typingPipeline != null && charTypeTimer <= 0) {
            typingPipeline = null
            gameSession.handler.onChatEndTyping()
        }
    }

    fun sendMessage(text: String) {
        history.append()
        gameSession.handler.onChatInput(Literal(text), pipeline.id)
        endTyping()
    }

    fun addMessage(message: ClientMessage) {
        val channel = message.channel

        // Если есть точно такое же сообщение
        val similar = messages.toList()
            .takeLast(8)
            .find { it.channel != SYSTEM_CHANNEL && it.channel == channel && it.text == message.text }
        if (similar != null) {
            similar.repeat += 1
            return
        }

        messagesMap[message.id] = message

        val authorId = message.player
        val mainPlayerId = gameSession.mainPlayer.id

        val available = canDisplayMessage(message, spy)
        val visible = shouldDisplayMessage(message, chatBar, available)

        if (visible) {
            chatBar.markRead(channel.id)
        } else if (available && authorId != mainPlayerId) {
            chatBar.markUnread(channel.id)
        }

        hud.addMessage(message)
    }

    fun deleteMessage(id: MessageId) {
        val toDelete = messagesMap[id] ?: return
        if (toDelete.player == gameSession.mainPlayer.id) {
            deleteSelfMessage(toDelete)
        }
        messagesMap.remove(id)
        hud.removeMessage(id)
    }

    fun clearMessages() {
        messagesMap.clear()
        hud.clearMessages()
    }

    private fun deleteSelfMessage(message: ClientMessage) {
        gameSession.handler.onChatMessageDelete(message)
    }

    fun updateOptions() {
        hud.invalidateMessages()
    }
}
