package org.lain.engine.chat

import kotlinx.serialization.Serializable
import org.lain.engine.util.Color

sealed class MessagePropagation {
    data class Distance(val radius: Int) : MessagePropagation()
    object Global : MessagePropagation()
}

sealed class Selector {
    @Serializable
    data class Prefix(val value: String) : Selector()
    @Serializable
    data class Regex(
        val expression: String,
        val remove: String? = null
    ) : Selector()
}

data class ServiceChatChannel(
    val id: ChatChannelId,
    val name: String,
    val format: String,
    val messagePropagation: MessagePropagation? = null,
    val spectator: Boolean = false,
    val selectors: List<Selector> = listOf(),
    val notify: Boolean = false,
    val permission: Boolean = false,
    val heads: Boolean = false,
    val mentions: Boolean = true,
    val background: Color? = null,
    val typeIndicatorRange: Int? = null,
    val typeIndicator: Boolean = true,
) {
    companion object {
        val SYSTEM = ServiceChatChannel(
            ChatChannelId("system"),
            "Система",
            "{text}",
            MessagePropagation.Global
        )
    }
}

data class ServiceChatSettings(
    val placeholders: Map<String, String> = mapOf(),
    val channels: List<ServiceChatChannel> = listOf(),
    val joinMessage: String = BUILTIN_JOIN_MESSAGE,
    val joinMessageEnabled: Boolean = true,
    val leaveMessage: String = BUILTIN_LEAVE_MESSAGE,
    val leaveMessageEnabled: Boolean = true,
    val pmFormat: String = BUILTIN_FORMAT_PM,
) {
    val pmChannel = ServiceChatChannel(
        ChatChannelId("pm"),
        "Личные сообщения",
        pmFormat,
        notify = true
    )

    companion object {
        const val BUILTIN_FORMAT_PM = "{author_name} -> {recipient_name}: {text}"

        const val BUILTIN_JOIN_MESSAGE = "+ {author_name}"
        const val BUILTIN_LEAVE_MESSAGE = "- {author_name}"
    }
}