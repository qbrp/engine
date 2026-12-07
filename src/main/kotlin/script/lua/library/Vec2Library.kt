package org.lain.engine.script.lua.library

import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.luaTable
import org.lain.engine.script.lua.luaUserdataTable
import org.lain.engine.script.lua.luaValue
import org.lain.engine.util.math.MutableVec2
import org.luaj.vm2.LuaError
import org.luaj.vm2.LuaUserdata
import org.luaj.vm2.LuaValue
import org.luaj.vm2.LuaValue.NIL

class Vec2Library(private val lua: LuaScriptEngine) {
    private val functions = with(lua) {
        luaUserdataTable<MutableVec2> {
            functionSelf("copy") { vector -> coerceToLua(MutableVec2(vector)) }
            functionSelf2("set") { vector, other ->
                vector.set(other.asVec2())
                NIL
            }
            functionSelf2("add") { vector, other ->
                vector.addMutate(other.asVec2())
                NIL
            }
            functionSelf2("sub") { vector, other ->
                vector.subMutate(other.asVec2())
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
            functionSelf2("dot") { vector, other -> luaValue(vector.dot(other.asVec2()).toDouble()) }
            functionSelf("length_squared") { vector -> luaValue(vector.lengthSquared().toDouble()) }
            functionSelf("length") { vector -> luaValue(vector.length().toDouble()) }
            functionSelf("normalized") { vector -> coerceToLua(vector.normalize(MutableVec2())) }
            functionSelf2("distance_squared") { vector, other ->
                luaValue(vector.squaredDistanceTo(other.asVec2()).toDouble())
            }
            functionSelf2("distance") { vector, other -> luaValue(vector.distance(other.asVec2()).toDouble()) }
            functionSelf3("lerp") { vector, other, alpha ->
                vector.set(vector.lerp(other.asVec2(), alpha.checknumber().tofloat()))
                NIL
            }
            functionSelf3("lerped") { vector, other, alpha ->
                coerceToLua(vector.lerp(other.asVec2(), alpha.checknumber().tofloat(), MutableVec2()))
            }
        }
    }

    private val operatorFunctions = with(lua) {
        luaTable {
            index { self, key ->
                when (key.tojstring()) {
                    "x" -> luaValue(self.asVec2().x.toDouble())
                    "y" -> luaValue(self.asVec2().y.toDouble())
                    else -> functions[key]
                }
            }
            newIndex { self, key, value ->
                when (key.tojstring()) {
                    "x" -> self.asVec2().x = value.checknumber().tofloat()
                    "y" -> self.asVec2().y = value.checknumber().tofloat()
                    else -> throw LuaError("У vec2 нет изменяемого поля '${key.tojstring()}'")
                }
            }
            function2("__add") { left, right ->
                coerceToLua(left.asVec2().add(right.asVec2(), MutableVec2()))
            }
            function2("__sub") { left, right ->
                coerceToLua(left.asVec2().sub(right.asVec2(), MutableVec2()))
            }
            function1("__unm") { value ->
                coerceToLua(value.asVec2().scale(-1f, MutableVec2()))
            }
            function2("__mul") { left, right ->
                val (vector, scalar) = if (left.isnumber()) {
                    right.asVec2() to left.checknumber().tofloat()
                } else {
                    left.asVec2() to right.checknumber().tofloat()
                }
                coerceToLua(vector.scale(scalar, MutableVec2()))
            }
            function2("__div") { value, scalar ->
                coerceToLua(value.asVec2().divide(scalar.checknumber().tofloat(), MutableVec2()))
            }
            function2("__eq") { left, right ->
                val a = left.asVec2()
                val b = right.asVec2()
                luaValue(a.x == b.x && a.y == b.y)
            }
            tostring { value ->
                val vector = value.asVec2()
                "vec2(${vector.x}, ${vector.y})"
            }
        }
    }

    val library = with(lua) {
        luaTable {
            "operator_functions"(operatorFunctions)
            "functions"(functions)
            function2("new") { x, y ->
                coerceToLua(MutableVec2(x.optdouble(0.0).toFloat(), y.optdouble(0.0).toFloat()))
            }
        }
    }

    fun coerceToLua(vec: MutableVec2): LuaUserdata =
        LuaUserdata(vec).also { it.setmetatable(operatorFunctions) }
}

fun LuaValue.asVec2(): MutableVec2 = checkuserdata(MutableVec2::class.java) as MutableVec2

context(lua: LuaScriptEngine)
fun MutableVec2.coerceToLua(): LuaValue = lua.vec2Library.coerceToLua(this)
