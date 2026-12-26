package org.lain.engine.script.lua

import org.lain.cyberia.ecs.EntityId
import org.lain.engine.script.EngineId
import org.lain.engine.script.lua.library.toLuaUserdata
import org.lain.engine.script.lua.library.toLuaEntityRef
import org.lain.engine.script.lua.library.text.toLuaUserdata
import org.lain.engine.util.math.EVec3
import org.lain.engine.util.math.Vec2
import org.lain.engine.util.math.asMutable
import org.lain.engine.util.text.ClickEvent
import org.lain.engine.util.text.HoverEvent
import org.lain.engine.util.text.TextNode
import org.lain.engine.util.text.TextStyle
import org.luaj.vm2.LuaInteger
import org.luaj.vm2.LuaNumber
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue
import org.lain.engine.util.Color
import org.lain.engine.util.text.SpannedText
import org.lain.engine.util.text.TextSpan
import java.time.Instant

// Типы данных

fun luaValue(string: String) = LuaValue.valueOf(string)

fun luaValue(int: Int) = LuaValue.valueOf(int)

fun luaValue(boolean: Boolean) = LuaValue.valueOf(boolean)

fun luaValue(double: Double) = LuaValue.valueOf(double)

fun luaValue(long: Long) = LuaInteger.valueOf(long)

fun String.luaStr(): LuaValue = luaValue(this)

fun Boolean.luaBool(): LuaValue = luaValue(this)

fun Double.luaNum(): LuaValue = luaValue(this)

fun Int.luaNum(): LuaInteger = luaValue(this)

fun Long.luaNum(): LuaNumber = luaValue(this)

inline fun <reified T : Any> LuaValue.userdataOrNull(): T? = touserdata() as? T

inline fun <reified T : Any> LuaValue.checkUserdata(): T = checkuserdata(T::class.java) as T

//// Коллекции

// Таблицы

fun <K, V> LuaTable.toMap(
    keyTransform: (LuaValue) -> K,
    valueTransform: (LuaValue) -> V
): Map<K, V> {
    val map = mutableMapOf<K, V>()
    for (key in keys()) {
        map[keyTransform(key)] = valueTransform(get(key))
    }
    return map
}

fun <V> LuaTable.toMap(valueTransform: (LuaValue) -> V): Map<String, V> {
    return toMap(
        keyTransform = { it.tojstring() },
        valueTransform = valueTransform
    )
}

fun <K, V> Map<K, V>.toLuaTable(
    keyTransform: (K) -> LuaValue,
    valueTransform: (V) -> LuaValue
): LuaTable {
    val table = LuaTable()
    this@toLuaTable.entries.forEach { (key, value) ->
        table[keyTransform(key)] = valueTransform(value)
    }
    return table
}

fun LuaTable.toStringMap(): Map<String, String> {
    return toMap { it.tojstring() }
}

// Списки

fun <T> Collection<T>.toLuaTable(transform: (T) -> LuaValue): LuaTable {
    return LuaTable.listOf(
        map(transform).toTypedArray()
    )
}

fun <T> LuaTable.toList(valueTransform: (LuaValue) -> T): List<T> {
    val list = mutableListOf<T>()
    for (i in 1..this.length()) {
        list.add(valueTransform(this.get(i)))
    }
    return list
}

fun LuaTable.toStringList() = toList { elem -> elem.checkjstring() }

/// Any

context(lua: LuaScriptEngine)
fun Any?.toLuaValue(): LuaValue = when (this) {
    null -> LuaValue.NIL
    is LuaValue -> this
    is LuaCollectionAccess -> toLuaValue()

    is String -> LuaValue.valueOf(this)
    is Int -> LuaValue.valueOf(this)
    is Double -> LuaValue.valueOf(this)
    is Float -> LuaValue.valueOf(this.toDouble())
    is Boolean -> LuaValue.valueOf(this)

    is Instant -> toLuaUserdata()
    is EntityId -> toLuaEntityRef()
    is EngineId -> toLuaUserdata()
    is Color -> toLuaUserdata()
    is Vec2 -> asMutable().toLuaUserdata()
    is EVec3 -> asMutable().toLuaUserdata()
    is TextNode -> toLuaUserdata()
    is TextStyle -> toLuaUserdata()
    is ClickEvent -> toLuaUserdata()
    is HoverEvent -> toLuaUserdata()
    is SpannedText -> toLuaUserdata()
    is TextSpan -> toLuaUserdata()

    else -> LuaValue.userdataOf(this)
}
