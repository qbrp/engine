package org.lain.engine.client.chat

import org.lain.engine.chat.ChatChannelId
import org.lain.engine.client.render.ui.chat.ChatBarUi

data class ChatBarSection(
    val channel: ChatChannel,
    var hide: Boolean,
    var unread: Boolean,
    var mentioned: Boolean
) {
    fun toggleHide() {
        hide = !hide
        if (!hide) markRead()
    }

    fun markRead() {
        unread = false
        mentioned = false
    }
}

class ChatBar(val chat: ClientChat) {
    val sections = mutableMapOf<ChatChannelId, ChatBarSection>()
    val ui: ChatBarUi = ChatBarUi(this)

    fun isHidden(channelId: ChatChannelId) = sections[channelId]?.hide == true

    fun toggleHide(channelId: ChatChannelId) {
        sections[channelId]?.toggleHide()
    }

    fun markUnread(channel: ChatChannelId) {
        sections[channel]?.unread = true
    }

    fun markRead(channel: ChatChannelId) {
        sections[channel]?.markRead()
    }

    fun markMentioned(channel: ChatChannelId) {
        sections[channel]?.mentioned = true
    }
}