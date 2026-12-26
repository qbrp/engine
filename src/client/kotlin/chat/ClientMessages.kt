package org.lain.engine.client.chat

import org.lain.engine.chat.*
import org.lain.engine.client.script.LookTextureReference
import org.lain.engine.player.PlayerId
import org.lain.engine.util.ecs.ComponentState
import org.lain.engine.util.Color
import org.lain.engine.util.atomicObservable
import org.lain.engine.util.text.SpannedText
import org.lain.engine.util.text.parseTextNode
import org.lain.engine.util.text.spanned

class ChatMessage(
    text: SpannedText,
    val channel: ChatChannelId,
    val player: PlayerId? = null,
    val spy: Boolean = false,
    head: LookTextureReference? = null,
    background: Color? = null,
    typewriterEffect: TypewriterEffect? = null,
    val id: MessageId,
    val componentState: ComponentState = ComponentState(),
    repeat: Int = 1,
) {
    val textState = atomicObservable(text)
    var text by textState

    val headState = atomicObservable(head)
    var head by headState

    val backgroundState = atomicObservable(background)
    var background by backgroundState

    val typewriterEffectState = atomicObservable(typewriterEffect)
    var typewriterEffect by typewriterEffectState

    val repeatState = atomicObservable(repeat)
    var repeat by repeatState
}

data class TypewriterEffect(
    val voiceBlip: VoiceBlip,
    val shake: Float
)

val SYSTEM_CHANNEL_ID = ChatChannelId("system")
val SYSTEM_CHANNEL = ChatChannel(SYSTEM_CHANNEL_ID, "Система")

// Решаем, видно ли в данный момент сообщение пользователю. Руководствуемся данными из чат-бара: сообщение должно быть доступно, а канал не скрыт
fun ChatMessage.shouldDisplay(chatField: ChatField): Boolean {
    return passesFilters(chatField) && !chatField.isChannelHidden(channel)
}

fun ChatMessage.passesFilters(chatField: ChatField) = chatField.filters.all { it.filter(this) }

fun SystemMessage(content: String) = SystemMessage(content.parseTextNode().spanned())

fun SystemMessage(content: SpannedText) = ChatMessage(
    content,
    ChatChannelId("system"),
    id = MessageId.next()
)
