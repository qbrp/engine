package org.lain.engine.test.client.chat

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.lain.engine.chat.ChatChannelId
import org.lain.engine.client.chat.ChatChannel
import org.lain.engine.client.script.ChatChannelUserdataType
import org.lain.engine.script.lua.toSharedLuaObservableMap
import org.lain.engine.script.lua.luaStr
import org.lain.engine.script.lua.checkUserdata
import org.lain.engine.test.support.LuaScriptEngineTestBase
import org.lain.engine.util.MapChange
import org.lain.engine.util.ObservableMap

class ChatChannelsApiTest : LuaScriptEngineTestBase() {
    @Test
    fun luaChannelMutationsUpdateTheObservableMap() = with(createLuaEngine("lua/chat_channels_api.lua")) {
        val channels = ObservableMap<ChatChannelId, ChatChannel>()
        val changes = mutableListOf<MapChange<ChatChannelId, ChatChannel>>()
        val subscription = channels.subscribe(changes::add)
        val channelType = ChatChannelUserdataType()
        val value = channels.toSharedLuaObservableMap(
            keyToLua = { it.value.luaStr() },
            keyFromLua = { ChatChannelId(it.checkjstring()) },
            valueToLua = { channelType.newInstance(it) },
            valueFromLua = { id, channel ->
                ChatChannel(id, if (channel.istable()) channel["name"].checkjstring() else channel.checkUserdata<ChatChannel>().name)
            },
        )
        val fixture = javaClass.getResourceAsStream("/lua/chat_channels_api.lua")!!
        fixture.use { globals.load(it, "chat_channels_api", "t", globals).call().call(value) }
        subscription.close()

        assertTrue(channels.isEmpty())
        val inserts = changes.filterIsInstance<MapChange.Insert<ChatChannelId, ChatChannel>>()
        assertEquals(listOf("ic", "ooc", "admin"), inserts.map { it.key.value })
        assertTrue(inserts.all { it.key == it.value.id })
        assertTrue(changes.last() is MapChange.Clear)
    }
}
