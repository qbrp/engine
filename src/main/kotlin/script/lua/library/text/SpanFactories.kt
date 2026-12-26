package org.lain.engine.script.lua.library.text

import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.LuaTableBuilder
import org.lain.engine.script.lua.luaTable
import org.lain.engine.util.text.TextSpan
import org.luaj.vm2.LuaUserdata

context(lua: LuaScriptEngine)
fun LuaTableBuilder.spanFactories() {
    SpanTypes.entries.forEach { type ->
        function1(type.name) { type.create(it).toLuaUserdata() }
    }
}

context(lua: LuaScriptEngine)
fun TextSpan.toLuaUserdata(): LuaUserdata {
    val span = this
    val type = SpanTypes.get(span)
    val fields = luaTable {
        "type"(type.name)
        type.writeFields(this, span)
    }
    return LuaUserdata(span, luaTable { "__index"(fields) })
}
