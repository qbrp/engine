package org.lain.engine.client.chat

import org.lain.engine.chat.ChatChannelId

class ChatChannel(
    val id: ChatChannelId,
    val name: String,
    var hide: Boolean = false,
    var unread: Boolean = false,
    var mentioned: Boolean = false
) {
    fun toggleHide() {
        hide = !hide
        if (!hide) markRead()
    }

    fun markRead() {
        unread = false
        mentioned = false
    }

    fun markUnread() {
        unread = false
    }

    fun markMentioned() {
        mentioned = true
    }
}