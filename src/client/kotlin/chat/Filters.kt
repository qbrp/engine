package org.lain.engine.client.chat

abstract class MessageFilter {
    var enabled = false
    abstract fun filter(message: ChatMessage): Boolean
}

class SpyFilter(private val chatField: ChatField) : MessageFilter() {
    override fun filter(message: ChatMessage): Boolean {
        return chatField.spy || !message.spy
    }
}