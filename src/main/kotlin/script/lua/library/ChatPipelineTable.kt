package org.lain.engine.script.lua.library

import org.lain.engine.chat.ChatPipeline
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.luaTable

context(lua: LuaScriptEngine)
fun ChatPipeline.toLuaValue() = luaTable {
    "id"(id.value)
    "name"(name)
    "color"(color.luaColor())
    "indicator_range"(indicatorRange)
}
