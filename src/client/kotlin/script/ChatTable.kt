package org.lain.engine.client.script

import org.lain.engine.chat.ChatChannelId
import org.lain.engine.chat.ChatPipeline
import org.lain.engine.chat.MessageId
import org.lain.engine.client.GameSession
import org.lain.engine.client.chat.ChatField
import org.lain.engine.client.chat.ChatChannel
import org.lain.engine.client.chat.ChatMessage
import org.lain.engine.client.chat.EngineMessageText
import org.lain.engine.client.chat.SYSTEM_CHANNEL_ID
import org.lain.engine.client.chat.TypewriterEffect
import org.lain.engine.player.PlayerId
import org.lain.engine.script.lua.LuaUserdataType
import org.lain.engine.script.lua.LuaScriptEngine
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
import org.lain.engine.script.lua.oneArgFunction
import org.lain.engine.script.lua.zeroArgFunction
import org.lain.engine.script.lua.toSharedLuaMutableList
import org.lain.engine.script.lua.toSharedLuaObservableMap
import org.lain.engine.script.lua.toList
import org.lain.engine.script.lua.toLuaTable
import org.lain.engine.script.lua.toLuaValue
import org.lain.engine.script.lua.toSharedLustList
import org.lain.engine.util.ecs.ComponentState
import org.lain.engine.util.text.Literal
import org.lain.engine.util.text.SpannedText
import org.lain.engine.util.text.TextNode
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue

// Здесь немного дроч с логикой, поскольку все сообщения неявно делятся на два типа:
// 1. Созданные в движке - не содержат эффекты, такие как typewriter
// 2. Созданные скриптом - имеют дополнительные оптимизиации хранения данных эффектов в памяти

private fun LuaValue.toMessageId() = MessageId(this.checkjstring())

context(lua: ClientLuaScriptEngine)
fun ChatTable(gameSession: GameSession) = luaTable {
    "base"(gameSession.baseChatField.toLuaUserdata())
    "fields"(gameSession.chatFields.toSharedLuaMutableList(
        valueToLua = { it.toLuaUserdata() },
        valueFromLua = { it.checkUserdata<ChatField>() },
    ))
    function0("field") {
        ChatField(gameSession, gameSession.baseChatField.pipelines.toMap()).toLuaUserdata()
    }
    function1("channel") { nameL ->
        val name = nameL.checkjstring()
        ChatChannel(ChatChannelId(name), name).toLuaUserdata()
    }
}

context(lua: ClientLuaScriptEngine)
fun ChatField.toLuaUserdata() = lua.chatFieldUserdataType.newInstance(this)

context(lua: ClientLuaScriptEngine)
fun ChatFieldUserdataType() = LuaUserdataType<ChatField> {
    indexSelf { field, key ->
        when (key.tojstring()) {
            "channels" -> field.channels.toSharedLuaObservableMap(
                keyToLua = { it.value.luaStr() },
                keyFromLua = { ChatChannelId(it.checkjstring()) },
                valueToLua = { it.toLuaUserdata() },
                valueFromLua = { id, value -> value.checkUserdata<ChatChannel>() }
            )
            "messages" -> field.messages.toSharedLuaMutableList(
                keyOf = { it.id },
                valueToLua = { it.toLuaUserdata() },
                valueFromLua = { value ->
                    value.toChatMessage().also {
                        require(it.channel in field.channels) { "Unknown chat channel ${it.channel}" }
                    }
                },
            )
            "tab" -> field.tabRoll.toSharedLuaMutableList(
                valueToLua = { it.toLuaUserdata() },
                valueFromLua = { it.checkUserdata() },
            )
            else -> NIL
        }
    }
    functionSelf2("get_message") { self, idL ->
        self.getMessage(idL.toMessageId())?.toLuaUserdata() ?: NIL
    }
    functionSelf2("remove_message") { self, idL ->
        self.deleteMessage(idL.toMessageId())?.toLuaUserdata() ?: NIL
    }
    functionSelf2("add_message") { self, messageL ->
        self.addMessage(messageL.checktable().toClientMessage()); NIL
    }
    functionSelf("rebuild_layout") { self ->
        self.rebuildLayout()
        NIL
    }
}

context(lua: ClientLuaScriptEngine)
private fun LuaValue.toChatMessage(): ChatMessage =
    if (istable()) checktable().toClientMessage() else checkUserdata<LuaClientMessage>().ref

context(lua: LuaScriptEngine)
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
fun LuaTable.toClientMessage(): ChatMessage {
    val textL = get("text")
    val stateL = get("state")
    val typewriterEffectL = get("typewriter_effect")
    val message = ChatMessage(
        text = textL.checkUserdata<SpannedText>(),
        channel = get("channel").nullable()?.checkjstring()?.let { ChatChannelId(it) } ?: SYSTEM_CHANNEL_ID,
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
    val ref: ChatMessage,
    typewriterEffect: LuaValue,
) {
    var typewriterEffect: LuaValue = typewriterEffect
        set(value) {
            ref.typewriterEffect = value.nullable()?.toTypewriterEffect()
            field = value
        }
    var text: LuaValue = text
        set(value) {
            ref.text = value.checkUserdata<SpannedText>()
            field = value
        }
}

context(lua: ClientLuaScriptEngine)
fun ChatMessage.toLuaUserdata() = lua.coercedMessages.getOrPut(id) {
    lua.chatMessageUserdataType.newInstance(
        LuaClientMessage(
            id = id.value.luaStr(),
            channel = channel.value.luaStr(),
            player = player?.toString()?.luaStr() ?: NIL,
            state = componentState.toLuaUserdata(),
            text = text.toLuaUserdata(),
            ref = this,
            typewriterEffect = NIL,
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
            "head" -> self.ref.head = value.nullable()?.checkUserdata<LookTextureReference>()
            "background" -> self.ref.background = value.nullable()?.checkColor()
            "repeat" -> self.ref.repeat = value.checkint()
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
