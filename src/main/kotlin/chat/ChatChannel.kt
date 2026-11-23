package org.lain.engine.chat

import kotlinx.serialization.Serializable

@JvmInline
@Serializable
value class ChatChannelId(val value: String) {
    override fun toString(): String = value
}