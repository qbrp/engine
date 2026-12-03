package org.lain.engine.script.lua

import org.lain.cyberia.ecs.EntityId
import org.lain.engine.script.EngineId
import org.lain.engine.script.SBool
import org.lain.engine.script.SEntityRef
import org.lain.engine.script.SId
import org.lain.engine.script.SInstant
import org.lain.engine.script.SInt
import org.lain.engine.script.SJvm
import org.lain.engine.script.SList
import org.lain.engine.script.SNil
import org.lain.engine.script.SNumber
import org.lain.engine.script.SString
import org.lain.engine.script.STable
import org.lain.engine.script.SVec2
import org.lain.engine.script.SVec3
import org.lain.engine.script.ScriptValue
import org.lain.engine.script.lua.library.coerceToLua
import org.lain.engine.script.lua.library.luaId
import org.lain.engine.script.lua.library.luaEntityRef
import org.lain.engine.script.lua.library.luaColor
import org.lain.engine.script.lua.library.toLuaInstant
import org.lain.engine.script.lua.library.text.coerceToLua
import org.lain.engine.util.math.Vec2
import org.lain.engine.util.math.EVec3
import org.lain.engine.util.math.ImmutableVec2
import org.lain.engine.util.math.ImmutableEVec3
import org.lain.engine.util.math.MutableEVec3
import org.lain.engine.util.text.ClickEvent
import org.lain.engine.util.text.HoverEvent
import org.lain.engine.util.text.TextNode
import org.lain.engine.util.text.TextStyle
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaUserdata
import org.luaj.vm2.LuaValue
import java.awt.Color
import java.time.Instant

context(lua: LuaScriptEngine)
fun LuaValue.toScriptValue(): ScriptValue = when(type()) {
    LuaValue.TNIL -> SNil
    LuaValue.TBOOLEAN -> SBool(toboolean())
    LuaValue.TINT -> SInt(toint())
    LuaValue.TNUMBER -> SNumber(todouble())
    LuaValue.TSTRING -> SString(tojstring())
    LuaValue.TTABLE -> {
        val table = checktable()
        val keys = table.keys()

        var isArray = true
        var maxIndex = 0

        for (key in keys) {
            if (!key.isint()) {
                isArray = false
                break
            }

            val index = key.toint()
            if (index <= 0) {
                isArray = false
                break
            }

            maxIndex = maxOf(maxIndex, index)
        }

        isArray = isArray && maxIndex == keys.size

        if (isArray) {
            SList(
                List(maxIndex) { index ->
                    table.get(index + 1).toScriptValue()
                }
            )
        } else {
            STable(
                buildMap(keys.size) {
                    for (key in keys) {
                        put(
                            key.toScriptValue(),
                            table.get(key).toScriptValue()
                        )
                    }
                }
            )
        }
    }
    LuaValue.TUSERDATA -> when (val userdata = checkuserdata()) {
        is EntityId -> SEntityRef(userdata)
        is Instant -> SInstant(userdata)
        is EngineId -> SId(userdata)
        is Vec2 -> SVec2(ImmutableVec2(userdata))
        is EVec3 -> SVec3(ImmutableEVec3(userdata))
        else -> SJvm(userdata)
    }
    else -> error("Unsupported Lua type: ${typename()}")
}

context(lua: LuaScriptEngine)
fun ScriptValue.toLuaValue(): LuaValue = when (this) {
    SNil -> LuaValue.NIL
    is SBool -> value.luaBool()
    is SNumber -> value.luaNum()
    is SString -> value.luaStr()
    is STable -> LuaTable.tableOf(
        values
            .toList()
            .flatMap { (k, v) -> listOf(k.toLuaValue(), v.toLuaValue()) }
            .toTypedArray()
    )
    is SId -> id.luaId()
    is SInt -> value.luaNum()
    is SEntityRef -> id.luaEntityRef()
    is SInstant -> instant.toLuaInstant()
    is SList -> values.toLuaList { it.toLuaValue() }
    is SVec2 -> vec2.coerceToLua()
    is SVec3 -> MutableEVec3(vec3).coerceToLua() // .. мутно
    is SJvm -> when (value) {
        is Color -> value.luaColor()
        is Vec2 -> value.coerceToLua()
        is TextNode -> value.coerceToLua()
        is TextStyle -> value.coerceToLua()
        is ClickEvent -> value.coerceToLua()
        is HoverEvent -> value.coerceToLua()
        else -> LuaUserdata(value)
    }
}
