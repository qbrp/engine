package org.lain.engine.script.lua.library

import org.lain.engine.chat.ChatPipeline
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.LuaUserdataType
import org.lain.engine.script.lua.NIL
import org.lain.engine.script.lua.luaNum
import org.lain.engine.script.lua.luaStr

context(lua: LuaScriptEngine)
fun ChatPipeline.coerceToLua() = lua.chatPipelineUserdataType.newInstance(this)

context(lua: LuaScriptEngine)
fun ChatPipelineUserdataType() = LuaUserdataType<ChatPipeline> {
    indexSelf { self, key ->
        when (key.tojstring()) {
            "id" -> self.id.engineId.luaId()
            "name" -> self.name.luaStr()
            "color" -> self.color.luaColor()
            "indicator_range" -> self.indicatorRange?.luaNum() ?: NIL
            else -> NIL
        }
    }
}