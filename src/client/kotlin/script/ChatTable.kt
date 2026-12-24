package org.lain.engine.client.script

import org.lain.engine.chat.ChatChannelId
import org.lain.engine.chat.ChatPipeline
import org.lain.engine.chat.MessageId
import org.lain.engine.client.chat.ChatBar
import org.lain.engine.client.chat.ChatChannel
import org.lain.engine.client.chat.ClientChat
import org.lain.engine.client.chat.ClientMessage
import org.lain.engine.client.chat.EngineMessageText
import org.lain.engine.client.chat.TypewriterEffect
import org.lain.engine.player.PlayerId
import org.lain.engine.script.lua.LuaUserdataType
import org.lain.engine.script.lua.NIL
import org.lain.engine.script.lua.checkUserdata
import org.lain.engine.script.lua.library.checkColor
import org.lain.engine.script.lua.library.toLuaUserdata
import org.lain.engine.script.lua.library.text.toLuaUserdata
import org.lain.engine.script.lua.luaBool
import org.lain.engine.script.lua.luaNum
import org.lain.engine.script.lua.luaStr
import org.lain.engine.script.lua.luaTable
import org.lain.engine.script.lua.nullable
import org.lain.engine.script.lua.asLuaList
import org.lain.engine.script.lua.asLuaMutableList
import org.lain.engine.script.lua.asLuaMutableMap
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
        chat.tabRoll.asLuaMutableList(
            valueToLua = { it.toLuaUserdata() },
            valueFromLua = { it.checkUserdata<ChatPipeline>() }
        )
    )
    "bar"(ChatBarTable(chat.bar))
    "messages"(
            chat.messages.asLuaList(valueToLua = { it.toLuaUserdata(chat) })
    )

    function1("get_message") { messageIdL ->
        chat.getMessage(messageIdL.toMessageId())?.toLuaUserdata(chat) ?: NIL
    }
    function1("remove_message") { messageIdL ->
        chat.deleteMessage(messageIdL.toMessageId())?.toLuaUserdata(chat) ?: NIL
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
        bar.sections.asLuaMutableMap(
            keyToLua = { it.value.luaStr() },
            keyFromLua = { ChatChannelId(it.tojstring()) },
            valueToLua = { it.channel.toLuaUserdata() },
            valueFromLua = {
                val table = it.checktable()
                ChatChannel(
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
fun ChatChannel.toLuaUserdata() = lua.chatChannelUserdataType.newInstance(this)

context(lua: ClientLuaScriptEngine)
fun LuaTable.toClientMessage(chat: ClientChat): ClientMessage {
    val textL = get("text")
    val stateL = get("state")
    val typewriterEffectL = get("typewriter_effect")
    val message = ClientMessage(
        text = EngineMessageText(textL.checkUserdata<TextNode>()),
        channel = ChatChannelId(get("channel").checkjstring()),
        player = get("player").nullable()?.checkjstring()?.let { PlayerId.fromString(it) },
        spy = get("spied").nullable()?.checkboolean() ?: false,
        head = get("head").nullable()?.checkUserdata<LookTextureReference>(),
        background = get("background").nullable()?.checkColor(),
        typewriterEffect = typewriterEffectL.nullable()?.toTypewriterEffect(),
        id = get("id").nullable()?.checkjstring()?.let { MessageId(it) } ?: MessageId.next(),
        componentState = stateL.nullable()?.checkUserdata<ComponentState>() ?: ComponentState(),
        repeat = get("repeat").nullable()?.checkint() ?: 1,
    )
    val coerced = LuaClientMessage(
        id = message.id.value.luaStr(),
        channel = message.channel.value.luaStr(),
        player = message.player?.toString()?.luaStr() ?: NIL,
        state = stateL.nullable() ?: message.componentState.toLuaUserdata(),
        text = textL,
        ref = message,
        typewriterEffect = typewriterEffectL,
        chat = chat,
    )
    lua.coercedMessages[message.id] = lua.chatMessageUserdataType.newInstance(coerced)
    return message
}

fun LuaTable.toTypewriterEffect() = TypewriterEffect(
    voiceBlip = get("voice_blip").checkUserdata<LuaVoiceBlip>().ref,
    shake = get("shake").checknumber().tofloat(),
)

fun LuaValue.toTypewriterEffect(): TypewriterEffect =
    if (istable()) checktable().toTypewriterEffect() else checkUserdata<LuaTypewriterEffect>().ref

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
            ref.text = EngineMessageText(value.checkUserdata<TextNode>())
            chat.hud.getMessage(ref.id)?.rebuild()
            field = value
        }
}

context(lua: ClientLuaScriptEngine)
fun ClientMessage.toLuaUserdata(chat: ClientChat) = lua.coercedMessages.getOrPut(id) {
    val node = (text as? EngineMessageText)?.node ?: Literal(text.contentString())
    lua.chatMessageUserdataType.newInstance(
        LuaClientMessage(
            id = id.value.luaStr(),
            channel = channel.value.luaStr(),
            player = player?.toString()?.luaStr() ?: NIL,
            state = componentState.toLuaUserdata(),
            text = node.toLuaUserdata(),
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
            "head" -> self.ref.head?.toLuaUserdata() ?: NIL
            "background" -> self.ref.background?.toLuaUserdata() ?: NIL
            "repeat" -> self.ref.repeat.luaNum()
            "typewriter_effect" -> self.typewriterEffect
            else -> NIL
        }
    }
    newIndexSelf { self, key, value ->
        when (key.tojstring()) {
            "text" -> self.text = value
            "head" -> self.ref.head = value.checkUserdata<LookTextureReference>()
            "color" -> self.ref.background = value.checkColor()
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
fun LuaTypewriterEffect.toLuaUserdata() = lua.typewriterEffectUserdataType.newInstance(this)
