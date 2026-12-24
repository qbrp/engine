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
            functionSelf("copy") { vector -> toLuaUserdata(MutableVec2(vector)) }
            functionSelf2("set") { vector, other ->
                vector.set(other.checkVec2())
                NIL
            }
            functionSelf2("add") { vector, other ->
                vector.addMutate(other.checkVec2())
                NIL
            }
            functionSelf2("sub") { vector, other ->
                vector.subMutate(other.checkVec2())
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
            functionSelf2("dot") { vector, other -> luaValue(vector.dot(other.checkVec2()).toDouble()) }
            functionSelf("length_squared") { vector -> luaValue(vector.lengthSquared().toDouble()) }
            functionSelf("length") { vector -> luaValue(vector.length().toDouble()) }
            functionSelf("normalized") { vector -> toLuaUserdata(vector.normalize(MutableVec2())) }
            functionSelf2("distance_squared") { vector, other ->
                luaValue(vector.squaredDistanceTo(other.checkVec2()).toDouble())
            }
            functionSelf2("distance") { vector, other -> luaValue(vector.distance(other.checkVec2()).toDouble()) }
            functionSelf3("lerp") { vector, other, alpha ->
                vector.set(vector.lerp(other.checkVec2(), alpha.checknumber().tofloat()))
                NIL
            }
            functionSelf3("lerped") { vector, other, alpha ->
                toLuaUserdata(vector.lerp(other.checkVec2(), alpha.checknumber().tofloat(), MutableVec2()))
            }
        }
    }

    private val operatorFunctions = with(lua) {
        luaTable {
            index { self, key ->
                when (key.tojstring()) {
                    "x" -> luaValue(self.checkVec2().x.toDouble())
                    "y" -> luaValue(self.checkVec2().y.toDouble())
                    else -> functions[key]
                }
            }
            newIndex { self, key, value ->
                when (key.tojstring()) {
                    "x" -> self.checkVec2().x = value.checknumber().tofloat()
                    "y" -> self.checkVec2().y = value.checknumber().tofloat()
                    else -> throw LuaError("У vec2 нет изменяемого поля '${key.tojstring()}'")
                }
            }
            function2("__add") { left, right ->
                toLuaUserdata(left.checkVec2().add(right.checkVec2(), MutableVec2()))
            }
            function2("__sub") { left, right ->
                toLuaUserdata(left.checkVec2().sub(right.checkVec2(), MutableVec2()))
            }
            function1("__unm") { value ->
                toLuaUserdata(value.checkVec2().scale(-1f, MutableVec2()))
            }
            function2("__mul") { left, right ->
                val (vector, scalar) = if (left.isnumber()) {
                    right.checkVec2() to left.checknumber().tofloat()
                } else {
                    left.checkVec2() to right.checknumber().tofloat()
                }
                toLuaUserdata(vector.scale(scalar, MutableVec2()))
            }
            function2("__div") { value, scalar ->
                toLuaUserdata(value.checkVec2().divide(scalar.checknumber().tofloat(), MutableVec2()))
            }
            function2("__eq") { left, right ->
                val a = left.checkVec2()
                val b = right.checkVec2()
                luaValue(a.x == b.x && a.y == b.y)
            }
            tostring { value ->
                val vector = value.checkVec2()
                "vec2(${vector.x}, ${vector.y})"
            }
        }
    }

    val library = with(lua) {
        luaTable {
            "operator_functions"(operatorFunctions)
            "functions"(functions)
            function2("new") { x, y ->
                toLuaUserdata(MutableVec2(x.optdouble(0.0).toFloat(), y.optdouble(0.0).toFloat()))
            }
        }
    }

    fun toLuaUserdata(vec: MutableVec2): LuaUserdata =
        LuaUserdata(vec).also { it.setmetatable(operatorFunctions) }
}

fun LuaValue.checkVec2(): MutableVec2 = checkuserdata(MutableVec2::class.java) as MutableVec2

context(lua: LuaScriptEngine)
fun MutableVec2.toLuaUserdata(): LuaUserdata = lua.vec2Library.toLuaUserdata(this)
