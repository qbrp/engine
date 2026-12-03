package org.lain.engine.client.chat

import org.lain.engine.chat.ChatChannelId

data class ChatBarSection(
    val channel: ChatChannel,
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
}

class ChatBar(val chat: ClientChat) {
    val sections = mutableMapOf(
        SYSTEM_CHANNEL_ID to ChatBarSection(SYSTEM_CHANNEL)
    )

    fun isHidden(channelId: ChatChannelId) = sections[channelId]?.hide == true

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
