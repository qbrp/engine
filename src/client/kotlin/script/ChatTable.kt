package org.lain.engine.client.script

import org.lain.engine.chat.ChatChannelId
import org.lain.engine.chat.ChatPipeline
import org.lain.engine.chat.MessageId
import org.lain.engine.client.chat.ChatBar
import org.lain.engine.client.chat.ChatBarSection
import org.lain.engine.client.chat.ChatChannel
import org.lain.engine.client.chat.ClientChat
import org.lain.engine.client.chat.ClientMessage
import org.lain.engine.client.chat.EngineMessageText
import org.lain.engine.client.chat.TypewriterEffect
import org.lain.engine.player.PlayerId
import org.lain.engine.script.lua.LuaUserdataType
import org.lain.engine.script.lua.NIL
import org.lain.engine.script.lua.asUserdataOrThrow
import org.lain.engine.script.lua.library.asColor
import org.lain.engine.script.lua.library.coerceToLua
import org.lain.engine.script.lua.library.text.coerceToLua
import org.lain.engine.script.lua.library.luaColor
import org.lain.engine.script.lua.luaBool
import org.lain.engine.script.lua.luaNum
import org.lain.engine.script.lua.luaStr
import org.lain.engine.script.lua.luaTable
import org.lain.engine.script.lua.nullable
import org.lain.engine.script.lua.toLuaListUserdata
import org.lain.engine.script.lua.toLuaMutableListUserdata
import org.lain.engine.script.lua.toLuaMutableMapUserdata
import org.lain.engine.util.ecs.ComponentState
import org.lain.engine.util.text.Literal
import org.lain.engine.util.text.TextNode
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue

// Здесь немного дроч с логикой, поскольку все сообщения неявно делятся на два типа:
// 1. Созданные в движке - не содержат эффекты, такие как typewriter
// 2. Созданные скриптом - имеют дополнительные оптимизиации хранения данных эффектов в памяти

private fun LuaValue.toMessageId() = MessageId(this.checkjstring())

context(lua: ClientLuaScriptEngine)
fun ChatTable(chat: ClientChat) = luaTable {
    "tab"(
        chat.tabRoll.toLuaMutableListUserdata(
            valueToLua = { it.coerceToLua() },
            valueFromLua = { it.asUserdataOrThrow<ChatPipeline>() }
        )
    )
    "bar"(ChatBarTable(chat.bar))
    "messages"(
            chat.messages.toLuaListUserdata(valueToLua = { it.coerceToLua(chat) })
    )

    function1("get_message") { messageIdL ->
        chat.getMessage(messageIdL.toMessageId())?.coerceToLua(chat) ?: NIL
    }
    function1("remove_message") { messageIdL ->
        chat.deleteMessage(messageIdL.toMessageId())?.coerceToLua(chat) ?: NIL
    }
    function1("add_message") { messageL ->
        chat.addMessage(messageL.checktable().toClientMessage(chat))
        NIL
    }
    function0("rebuild") {
        chat.hud.invalidateMessages()
        NIL
    }
}

context(lua: ClientLuaScriptEngine)
fun ChatBarTable(bar: ChatBar) = luaTable {
    "channels"(
        bar.sections.toLuaMutableMapUserdata(
            keyToLua = { it.value.luaStr() },
            keyFromLua = { ChatChannelId(it.tojstring()) },
            valueToLua = { it.channel.coerceToLua() },
            valueFromLua = {
                val table = it.checktable()
                ChatBarSection(
                    ChatChannel(
                        table["name"].tojstring()
                    )
                )
            }
        )
    )
}

context(lua: ClientLuaScriptEngine)
fun ChatChannelUserdataType() = LuaUserdataType<ChatChannel> {
    indexSelf { self, key ->
        when (key.tojstring()) {
            "name" -> self.name.luaStr()
            else -> NIL
        }
    }
}

context(lua: ClientLuaScriptEngine)
fun ChatChannel.coerceToLua() = lua.chatChannelUserdataType.newInstance(this)

context(lua: ClientLuaScriptEngine)
fun LuaTable.toClientMessage(chat: ClientChat): ClientMessage {
    val textL = get("text")
    val stateL = get("state")
    val typewriterEffectL = get("typewriter_effect")
    val message = ClientMessage(
        text = EngineMessageText(textL.asUserdataOrThrow<TextNode>()),
        channel = ChatChannelId(get("channel").checkjstring()),
        player = get("player").nullable()?.checkjstring()?.let { PlayerId.fromString(it) },
        spy = get("spied").nullable()?.checkboolean() ?: false,
        head = get("head").nullable()?.asUserdataOrThrow<LookTextureReference>(),
        background = get("background").nullable()?.asColor(),
        typewriterEffect = typewriterEffectL.nullable()?.toTypewriterEffect(),
        id = get("id").nullable()?.checkjstring()?.let { MessageId(it) } ?: MessageId.next(),
        componentState = stateL.nullable()?.asUserdataOrThrow<ComponentState>() ?: ComponentState(),
        repeat = get("repeat").nullable()?.checkint() ?: 1,
    )
    val coerced = LuaClientMessage(
        id = message.id.value.luaStr(),
        channel = message.channel.value.luaStr(),
        player = message.player?.toString()?.luaStr() ?: NIL,
        state = stateL.nullable() ?: message.componentState.coerceToLua(),
        text = textL,
        ref = message,
        typewriterEffect = typewriterEffectL,
        chat = chat,
    )
    lua.coercedMessages[message.id] = lua.chatMessageUserdataType.newInstance(coerced)
    return message
}

fun LuaTable.toTypewriterEffect() = TypewriterEffect(
    voiceBlip = get("voice_blip").asUserdataOrThrow<LuaVoiceBlip>().ref,
    shake = get("shake").checknumber().tofloat(),
)

fun LuaValue.toTypewriterEffect(): TypewriterEffect =
    if (istable()) checktable().toTypewriterEffect() else asUserdataOrThrow<LuaTypewriterEffect>().ref

class LuaClientMessage(
    val id: LuaValue,
    val channel: LuaValue,
    val player: LuaValue,
    val state: LuaValue,
    text: LuaValue,
    val ref: ClientMessage,
    typewriterEffect: LuaValue,
    val chat: ClientChat,
) {
    var typewriterEffect: LuaValue = typewriterEffect
        set(value) {
            ref.typewriterEffect = value.nullable()?.toTypewriterEffect()
            field = value
        }
    var text: LuaValue = text
        set(value) {
            ref.text = EngineMessageText(value.asUserdataOrThrow<TextNode>())
            chat.hud.getMessage(ref.id)?.rebuild()
            field = value
        }
}

context(lua: ClientLuaScriptEngine)
fun ClientMessage.coerceToLua(chat: ClientChat) = lua.coercedMessages.getOrPut(id) {
    val node = (text as? EngineMessageText)?.node ?: Literal(text.contentString())
    lua.chatMessageUserdataType.newInstance(
        LuaClientMessage(
            id = id.value.luaStr(),
            channel = channel.value.luaStr(),
            player = player?.toString()?.luaStr() ?: NIL,
            state = componentState.coerceToLua(),
            text = node.coerceToLua(),
            ref = this,
            typewriterEffect = NIL,
            chat = chat,
        )
    )
}

context(lua: ClientLuaScriptEngine)
fun ChatMessageUserdataType() = LuaUserdataType<LuaClientMessage> {
    indexSelf { self, key ->
        when (key.tojstring()) {
            "id" -> self.id
            "channel" -> self.channel
            "player" -> self.player
            "state" -> self.state
            "text" -> self.text
            "spied" -> self.ref.spy.luaBool()
            "head" -> self.ref.head?.coerceToLua() ?: NIL
            "background" -> self.ref.background?.luaColor() ?: NIL
            "repeat" -> self.ref.repeat.luaNum()
            "typewriter_effect" -> self.typewriterEffect
            else -> NIL
        }
    }
    newIndexSelf { self, key, value ->
        when (key.tojstring()) {
            "text" -> self.text = value
            "head" -> self.ref.head = value.asUserdataOrThrow<LookTextureReference>()
            "color" -> self.ref.background = value.asColor()
            "repeat" -> self.ref.repeat.luaNum()
            "typewriter_effect" -> self.typewriterEffect = value
        }
    }
}

class LuaTypewriterEffect(
    val voiceBlip: LuaValue,
    val ref: TypewriterEffect,
)

context(lua: ClientLuaScriptEngine)
fun TypewriterEffectUserdataType() = LuaUserdataType<LuaTypewriterEffect> {
    indexSelf { self, key ->
        when (key.tojstring()) {
            "shake" -> self.ref.shake.toDouble().luaNum()
            "voice_blip" -> self.voiceBlip
            else -> NIL
        }
    }
}

context(lua: ClientLuaScriptEngine)
fun LuaTypewriterEffect.coerceToLua() = lua.typewriterEffectUserdataType.newInstance(this)
