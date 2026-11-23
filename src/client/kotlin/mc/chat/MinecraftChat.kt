package org.lain.engine.client.mc.chat

import org.lain.engine.client.chat.*
import org.lain.engine.client.mc.injectClient
import kotlin.random.Random

object MinecraftChat {
    val client by injectClient()

    val chatManager get() = client.gameSession?.chatManager

    var isWritingCommand = false
    val chatInputTextShaking: Float = 0f

    fun clearMessages() {
        chatManager?.clearMessages()
    }

    fun deleteSelectedChatMessage() {
        chatManager?.hud?.selectedMessage?.let { chatManager?.deleteMessage(it.id) }
    }

    fun onChatScreenClose() {
        chatManager?.hud?.selectedMessage = null
    }

    fun selectedChatMessage(): ClientMessage? {
        return chatManager?.hud?.selectedMessage
    }

    fun onCloseChatInput() {
        chatManager?.endTyping()
    }

    fun updateChatInput(input: String) {
        isWritingCommand = input.startsWith("/")
    }

    fun getRandomShakeTranslation(): Float {
        return Random.nextFloat() * chatInputTextShaking
    }
}
