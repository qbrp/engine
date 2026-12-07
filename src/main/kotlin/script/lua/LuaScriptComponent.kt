package org.lain.engine.script.lua

import org.lain.engine.data.BoolVariant
import org.lain.engine.data.IntVariant
import org.lain.engine.data.NumVariant
import org.lain.engine.data.StringVariant
import org.lain.engine.data.Variant
import org.lain.engine.data.ScalarVariant
import org.lain.engine.script.*
import org.lain.engine.script.lua.library.LuaEntity
import org.lain.engine.util.property.ScriptValueBinding
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue

class LuaScriptComponent(
    val luaValue: LuaValue,
    override val type: ScriptComponentType,
    private val lua: LuaScriptEngine
) : ScriptComponent {
    override val value: Variant
        get() = with(lua) { luaValue.toDynamicSnapshot() }
    override val inspectionValueNode: ScriptValueBinding
        get() = with(lua) { resolveLuaInspectionValue(luaValue) }

    override fun toString(): String {
        return "${type.id}($value)"
    }
}

context(lua: LuaScriptEngine)
private fun resolveLuaInspectionValue(luaValue: LuaValue): ScriptValueBinding {
    return when (luaValue.type()) {
        LuaValue.TBOOLEAN -> LuaPrimitiveBinding(luaValue, BoolVariant(luaValue.toboolean()))
        LuaValue.TINT -> LuaPrimitiveBinding(luaValue, IntVariant(luaValue.toint()))
        LuaValue.TNUMBER -> LuaPrimitiveBinding(luaValue, NumVariant(luaValue.todouble()))
        LuaValue.TSTRING -> LuaPrimitiveBinding(luaValue, StringVariant(luaValue.tojstring()))
        LuaValue.TTABLE -> {
            val table = luaValue.checktable()
            val keys = table.keys()
            if (keys.all { it.isinttype() && it.toint() in 1..keys.size }) {
                LuaCollectionBinding(table, lua)
            } else {
                LuaTableBinding(table, lua)
            }
        }
        LuaValue.TUSERDATA -> when (val value = luaValue.checkuserdata()) {
            is LuaEntity -> LuaJvmBinding(luaValue, value.id)
            else -> LuaJvmBinding(luaValue, value)
        }
        LuaValue.TNIL -> error("Nil does not have an inspectable value")
        else -> error("Unsupported Lua type: ${luaValue.typename()}")
    }
}

open class LuaValueBinding(
    open val luaValue: LuaValue
) : ScriptValueBinding {
    override val identity: Any
        get() = luaValue
}

class LuaTableBinding(
    override val luaValue: LuaTable,
    private val lua: LuaScriptEngine
) : LuaValueBinding(luaValue), ScriptValueBinding.Table {
    override val entries: List<ScriptValueBinding.Table.Entry>
        get() = with(lua) {
            luaValue.keys().map { keyL ->
                val valueL = luaValue[keyL]
                val value = resolveLuaInspectionValue(valueL)
                val key = resolveLuaInspectionValue(keyL)
                ScriptValueBinding.Table.Entry(key, value)
            }
        }

    override fun set(key: Variant, value: Variant) = with(lua) {
        val luaKey = key.toLuaValue()
        luaValue.set(luaKey, value.toLuaValue())
    }

    override fun replace(entry: ScriptValueBinding.Table.Entry, value: Variant) = with(lua) {
        val liveKey = (entry.key as? LuaValueBinding)?.luaValue
            ?: error("Entry does not contain a Lua key")
        luaValue.set(liveKey, value.toLuaValue())
    }
}

class LuaCollectionBinding(
    override val luaValue: LuaTable,
    private val lua: LuaScriptEngine
) : LuaValueBinding(luaValue), ScriptValueBinding.List {
    override val values: List<ScriptValueBinding>
        get() = with(lua) {
            List(luaValue.keyCount()) { index ->
                resolveLuaInspectionValue(luaValue[index + 1])
            }
        }

    override fun set(index: Int, value: Variant) = with(lua) {
        luaValue.set(index + 1, value.toLuaValue())
    }

    override fun add(value: Variant): Unit = with(lua) {
        luaValue.set(luaValue.keyCount() + 1, value.toLuaValue())
    }
}

class LuaPrimitiveBinding(
    override val luaValue: LuaValue,
    override val value: ScalarVariant
) : LuaValueBinding(luaValue), ScriptValueBinding.Primitive

class LuaJvmBinding(
    override val luaValue: LuaValue,
    override val value: Any
) : LuaValueBinding(luaValue), ScriptValueBinding.Jvm {
    override val identity: Any
        get() = value
}

fun ScriptComponent.castLua() = this as LuaScriptComponent

val ScriptComponent.castedLuaValue
    get() = castLua().luaValue
