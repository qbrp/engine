package org.lain.engine.client.chat

import org.lain.engine.chat.*
import org.lain.engine.client.script.LookTextureReference
import org.lain.engine.player.PlayerId
import org.lain.engine.util.Color
import org.lain.engine.util.ecs.ComponentState

data class ClientMessage(
    val text: MessageText,
    val channel: ChatChannel,
    val author: String,
    val player: PlayerId? = null,
    val spy: Boolean = false,
    val head: LookTextureReference? = null,
    val background: Color? = null,
    val typewriterEffect: TypewriterEffect? = null,
    val id: MessageId,
    val componentState: ComponentState = ComponentState(),
    var repeat: Int = 1,
) {
    val backgroundColorInt = background?.integer
}

data class TypewriterEffect(
    val voiceBlip: VoiceBlip,
    val shake: Float
)

val SYSTEM_CHANNEL = ChatChannel(
    ChatChannelId("system"),
    "Система",
)

// Сначала решаем, можем ли мы вообще увидеть сообщение. Только в случае, если канал доступен и мы его отследили (или оно обычное)
fun canDisplayMessage(
    message: ClientMessage,
    spy: Boolean
): Boolean {
    return !message.spy || spy
}

// Решаем, видно ли в данный момент сообщение пользователю. Руководствуемся данными из чат-бара: сообщение должно быть доступно, а канал не скрыт
fun shouldDisplayMessage(
    message: ClientMessage,
    chatBar: ChatBar,
    available: Boolean
): Boolean {
    return available && !chatBar.isHidden(message.channel.id)
}

fun shouldDisplayMessage(message: ClientMessage, spy: Boolean, chatBar: ChatBar): Boolean {
    return shouldDisplayMessage(message, chatBar, canDisplayMessage(message, spy))
}

fun LiteralSystemMessage(content: String) = ClientMessage(
    MiniMessageText(content),
    SYSTEM_CHANNEL,
    "Система",
    id = MessageId.next()
)