package org.lain.engine.client.chat

import kotlinx.serialization.Serializable
import org.lain.engine.chat.ChatChannelId

@Serializable
data class ChatChannel(val name: String)