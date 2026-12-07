package org.lain.engine.script.lua

import org.lain.engine.data.*
import org.lain.engine.util.math.EVec3
import org.lain.engine.util.math.ImmutableEVec3
import org.lain.engine.util.math.ImmutableVec2
import org.lain.engine.util.math.Vec2
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaUserdata
import org.luaj.vm2.LuaValue
import java.time.Instant
import kotlin.reflect.KClass

context(lua: LuaScriptEngine)
fun LuaValue.toDynamicSnapshot(): Variant = when(type()) {
    LuaValue.TNIL -> Nil
    LuaValue.TBOOLEAN -> BoolVariant(toboolean())
    LuaValue.TINT -> IntVariant(toint())
    LuaValue.TNUMBER -> NumVariant(todouble())
    LuaValue.TSTRING -> StringVariant(tojstring())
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
            ListVariant(
                List(maxIndex) { index ->
                    table.get(index + 1).toDynamicSnapshot()
                }
            )
        } else {
            DictionaryVariant(
                buildMap(keys.size) {
                    for (key in keys) {
                        put(
                            key.toDynamicSnapshot(),
                            table.get(key).toDynamicSnapshot()
                        )
                    }
                }
            )
        }
    }
    LuaValue.TUSERDATA -> when (val userdata = checkuserdata()) {
        is Vec2 -> ImmutableVec2(userdata).encodeToTaggedVariant()
        is EVec3 -> ImmutableEVec3(userdata).encodeToTaggedVariant()
        else -> userdata.encodeToVariant(userdata::class as KClass<Any>)
    }
    else -> error("Unsupported Lua type: ${typename()}")
}

context(lua: LuaScriptEngine)
fun Variant.toLuaValue(): LuaValue = when (this) {
    Nil -> LuaValue.NIL
    is BoolVariant -> value.luaBool()
    is IntVariant -> value.luaNum()
    is NumVariant -> value.luaNum()
    is StringVariant -> value.luaStr()
    is DictionaryVariant -> LuaTable.tableOf(
        entries
            .toList()
            .flatMap { (k, v) -> listOf(k.toLuaValue(), v.toLuaValue()) }
            .toTypedArray()
    )
    is ListVariant -> values.toLuaList { it.toLuaValue() }
    is ObjectRef -> value.toLua()
    is IdVariant -> value.toLua()
    is TaggedVariant -> decode().toLua()
}
