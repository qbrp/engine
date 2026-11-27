package org.lain.engine.client.script

import org.lain.engine.chat.ChatPipeline
import org.lain.engine.client.chat.ClientChat
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.asUserdata
import org.lain.engine.script.lua.asUserdataOrThrow
import org.lain.engine.script.lua.library.coerceToLua
import org.lain.engine.script.lua.library.luaId
import org.lain.engine.script.lua.luaTable
import org.lain.engine.script.lua.toLuaMutableListUserdata

context(lua: ClientLuaScriptEngine)
fun ChatTable(chat: ClientChat) = luaTable {
    "tab"(
        chat.tabRoll.toLuaMutableListUserdata(
            valueToLua = { it.coerceToLua() },
            valueFromLua = { it.asUserdataOrThrow<ChatPipeline>() }
        )
    )
}