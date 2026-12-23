package org.lain.engine.script.lua

import org.lain.cyberia.ecs.EntityId
import org.lain.engine.script.EngineId
import org.lain.engine.script.lua.library.coerceToLua
import org.lain.engine.script.lua.library.luaColor
import org.lain.engine.script.lua.library.luaEntityRef
import org.lain.engine.script.lua.library.luaId
import org.lain.engine.script.lua.library.text.coerceToLua
import org.lain.engine.script.lua.library.toLuaInstant
import org.lain.engine.util.math.EVec3
import org.lain.engine.util.math.Vec2
import org.lain.engine.util.math.asMutable
import org.lain.engine.util.text.ClickEvent
import org.lain.engine.util.text.HoverEvent
import org.lain.engine.util.text.TextNode
import org.lain.engine.util.text.TextStyle
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue
import org.luaj.vm2.Varargs
import org.luaj.vm2.lib.OneArgFunction
import org.luaj.vm2.lib.ThreeArgFunction
import org.luaj.vm2.lib.TwoArgFunction
import org.luaj.vm2.lib.VarArgFunction
import java.time.Instant

context(lua: LuaScriptEngine)
fun luaTable(block: LuaTableBuilder.() -> Unit): LuaTable =
    LuaTableBuilder(lua).apply(block).build()

open class LuaTableBuilder(private val context: LuaScriptEngine) {
    protected val table = LuaTable()

    fun build(): LuaTable = table

    operator fun String.invoke(value: Any?) {
        table.set(this, with(context) { value.toLua() })
    }

    operator fun String.invoke(block: LuaTableBuilder.() -> Unit) {
        table.set(this, with(context) { luaTable(block) })
    }

    fun function(
        name: String,
        body: (Varargs) -> LuaValue
    ) {
        table.set(name, object : VarArgFunction() {
            override fun invoke(args: Varargs): Varargs {
                return body(args)
            }
        })
    }

    fun function0(
        name: String,
        body: () -> LuaValue
    ) {
        table.set(name, zeroArgFunction(body))
    }

    fun function1(
        name: String,
        body: (LuaValue) -> LuaValue
    ) {
        table.set(name, oneArgFunction(body))
    }

    fun function2(
        name: String,
        body: (LuaValue, LuaValue) -> LuaValue
    ) {
        table.set(name, twoArgFunction(body))
    }

    fun function3(
        name: String,
        body: (LuaValue, LuaValue, LuaValue) -> LuaValue
    ) {
        table.set(name, threeArgFunction(body))
    }

    fun function4(
        name: String,
        body: (LuaValue, LuaValue, LuaValue, LuaValue) -> LuaValue
    ) {
        table.set(name, fourArgFunction(body))
    }

    fun functionV(
        name: String,
        body: (Varargs) -> Varargs
    ) {
        table.set(name, object : VarArgFunction() {
            override fun invoke(args: Varargs): Varargs {
                return body(args)
            }
        })
    }

    fun method(
        name: String,
        body: LuaTable.(Varargs) -> LuaValue
    ) {
        table.set(name, object : VarArgFunction() {
            override fun invoke(args: Varargs): Varargs {
                return body(table, args)
            }
        })
    }

    fun metatable(block: LuaTableBuilder.() -> Unit) {
        table.setmetatable(
            LuaTableBuilder(context).apply(block).build()
        )
    }

    fun metatable(meta: LuaTable) {
        table.setmetatable(meta)
    }

    fun index(block: LuaTableBuilder.() -> Unit) {
        table.set("__index", with(context) { luaTable(block) })
    }

    fun index(fn: (LuaValue, LuaValue) -> LuaValue) {
        table.set("__index", object : TwoArgFunction() {
            override fun call(a: LuaValue, b: LuaValue): LuaValue {
                return fn(a, b)
            }
        })
    }

    fun newIndex(fn: (LuaValue, LuaValue, LuaValue) -> Unit) {
        table.set("__newindex", object : ThreeArgFunction() {
            override fun call(
                a: LuaValue,
                b: LuaValue,
                c: LuaValue
            ): LuaValue {
                fn(a, b, c)
                return LuaValue.NIL
            }
        })
    }

    fun call(fn: (Varargs) -> Varargs) {
        table.set("__call", object : VarArgFunction() {
            override fun invoke(args: Varargs): Varargs {
                return fn(args)
            }
        })
    }

    fun tostring(fn: (LuaValue) -> String) {
        table.set("__tostring", object : OneArgFunction() {
            override fun call(arg: LuaValue): LuaValue {
                return LuaValue.valueOf(fn(arg))
            }
        })
    }

    fun length(fn: (LuaValue) -> Int) {
        table.set("__len", object : OneArgFunction() {
            override fun call(arg: LuaValue): LuaValue {
                return LuaValue.valueOf(fn(arg))
            }
        })
    }
}

class UserdataLuaTableBuilder<T>(context: LuaScriptEngine) : LuaTableBuilder(context) {
    @Suppress("UNCHECKED_CAST")
    fun LuaValue.cast() = checkuserdata() as T

    private var inheritedMethods: LuaTable? = null

    fun inheritMethods(parent: LuaTable) {
        inheritedMethods = parent
        metatable(LuaTable().apply { set("__index", parent) })
    }

    fun indexSelf(fn: (self: T, key: LuaValue) -> LuaValue) {
        index { self, key ->
            table.rawget(key).takeUnless(LuaValue::isnil)
                ?: inheritedMethods?.get(key)?.takeUnless(LuaValue::isnil)
                ?: fn(self.cast(), key)
        }
    }

    fun newIndexSelf(fn: (self: T, key: LuaValue, value: LuaValue) -> Unit) {
        newIndex { self, key, value -> fn(self.cast(), key, value) }
    }

    fun functionSelf(name: String, body: (T) -> LuaValue) = function1(name) { self ->
        body(self.cast())
    }

    fun functionSelf2(name: String, body: (T, LuaValue) -> LuaValue) = function2(name) { self, arg1 ->
        body(self.cast(), arg1)
    }

    fun functionSelf3(name: String, body: (T, LuaValue, LuaValue) -> LuaValue) =
        function3(name) { self, arg1, arg2 ->
            body(self.cast(), arg1, arg2)
        }

    fun functionSelf4(name: String, body: (T, LuaValue, LuaValue, LuaValue) -> LuaValue) =
        function4(name) { self, arg1, arg2, arg3 ->
            body(self.cast(), arg1, arg2, arg3)
        }

    fun functionSelfV(name: String, body: (T, Varargs) -> Varargs) {
        functionV(name) { varargs ->
            body(varargs.arg1().cast(), varargs.subargs(2))
        }
    }

    fun lengthSelf(body: (T) -> Int) {
        length { self -> body(self.cast()) }
    }
}

context(lua: LuaScriptEngine)
fun <T> luaUserdataTable(builder: UserdataLuaTableBuilder<T>.() -> Unit) =
    UserdataLuaTableBuilder<T>(lua).apply(builder).build()
