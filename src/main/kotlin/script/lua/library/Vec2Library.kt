package org.lain.engine.script.lua.library

import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.luaTable
import org.lain.engine.script.lua.luaUserdataTable
import org.lain.engine.script.lua.luaValue
import org.lain.engine.util.math.MutableVec2
import org.lain.engine.util.math.Vec2
import org.luaj.vm2.LuaError
import org.luaj.vm2.LuaUserdata
import org.luaj.vm2.LuaValue
import org.luaj.vm2.LuaValue.NIL

class Vec2Library {
    private val functions = luaUserdataTable<MutableVec2> {
        functionSelf("copy") { vector -> coerceToLua(MutableVec2(vector)) }
        functionSelf2("set") { vector, other ->
            vector.set(other.asEngineVec2())
            NIL
        }
        functionSelf2("add") { vector, other ->
            vector.addMutate(other.asEngineVec2())
            NIL
        }
        functionSelf2("sub") { vector, other ->
            vector.subMutate(other.asEngineVec2())
            NIL
        }
        functionSelf2("mul") { vector, scalar ->
            val value = scalar.checknumber().tofloat()
            vector.x *= value
            vector.y *= value
            NIL
        }
        functionSelf2("div") { vector, scalar ->
            val value = scalar.checknumber().tofloat()
            vector.x /= value
            vector.y /= value
            NIL
        }
        functionSelf("normalize") { vector ->
            vector.set(vector.normalize())
            NIL
        }
        functionSelf2("dot") { vector, other -> luaValue(vector.dot(other.asEngineVec2()).toDouble()) }
        functionSelf("length_squared") { vector -> luaValue(vector.lengthSquared().toDouble()) }
        functionSelf("length") { vector -> luaValue(vector.length().toDouble()) }
        functionSelf("normalized") { vector -> coerceToLua(vector.normalize()) }
        functionSelf2("distance_squared") { vector, other ->
            luaValue(vector.squaredDistanceTo(other.asEngineVec2()).toDouble())
        }
        functionSelf2("distance") { vector, other -> luaValue(vector.distance(other.asEngineVec2()).toDouble()) }
        functionSelf3("lerp") { vector, other, alpha ->
            vector.set(vector.lerp(other.asEngineVec2(), alpha.checknumber().tofloat()))
            NIL
        }
        functionSelf3("lerped") { vector, other, alpha ->
            coerceToLua(vector.lerp(other.asEngineVec2(), alpha.checknumber().tofloat()))
        }
    }

    private val operatorFunctions = luaTable {
        index { self, key ->
            when (key.tojstring()) {
                "x" -> luaValue(self.asEngineVec2().x.toDouble())
                "y" -> luaValue(self.asEngineVec2().y.toDouble())
                else -> functions[key]
            }
        }
        newIndex { self, key, value ->
            when (key.tojstring()) {
                "x" -> self.asEngineVec2().x = value.checknumber().tofloat()
                "y" -> self.asEngineVec2().y = value.checknumber().tofloat()
                else -> throw LuaError("У vec2 нет изменяемого поля '${key.tojstring()}'")
            }
        }
        function2("__add") { left, right -> coerceToLua(left.asEngineVec2().add(right.asEngineVec2())) }
        function2("__sub") { left, right -> coerceToLua(left.asEngineVec2().sub(right.asEngineVec2())) }
        function1("__unm") { value -> coerceToLua(value.asEngineVec2().scale(-1f)) }
        function2("__mul") { left, right ->
            val (vector, scalar) = if (left.isnumber()) {
                right.asEngineVec2() to left.checknumber().tofloat()
            } else {
                left.asEngineVec2() to right.checknumber().tofloat()
            }
            coerceToLua(vector.scale(scalar))
        }
        function2("__div") { value, scalar ->
            coerceToLua(value.asEngineVec2().divide(scalar.checknumber().tofloat()))
        }
        function2("__eq") { left, right ->
            val a = left.asEngineVec2()
            val b = right.asEngineVec2()
            luaValue(a.x == b.x && a.y == b.y)
        }
        tostring { value ->
            val vector = value.asEngineVec2()
            "vec2(${vector.x}, ${vector.y})"
        }
    }

    val library = luaTable {
        "operator_functions"(operatorFunctions)
        "functions"(functions)
        function2("new") { x, y ->
            coerceToLua(MutableVec2(x.optdouble(0.0).toFloat(), y.optdouble(0.0).toFloat()))
        }
    }

    fun coerceToLua(vec: Vec2): LuaUserdata =
        LuaUserdata(vec as? MutableVec2 ?: MutableVec2(vec)).also { it.setmetatable(operatorFunctions) }
}

fun LuaValue.asEngineVec2(): MutableVec2 = checkuserdata(MutableVec2::class.java) as MutableVec2

context(lua: LuaScriptEngine)
fun Vec2.coerceToLua(): LuaValue = lua.vec2Library.coerceToLua(this)
