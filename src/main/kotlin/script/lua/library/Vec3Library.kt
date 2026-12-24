package org.lain.engine.script.lua.library

import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.luaTable
import org.lain.engine.script.lua.luaUserdataTable
import org.lain.engine.script.lua.luaValue
import org.lain.engine.util.math.MutableEVec3
import org.luaj.vm2.LuaUserdata
import org.luaj.vm2.LuaValue
import org.luaj.vm2.LuaValue.NIL

class Vec3Library(private val lua: LuaScriptEngine) {
    private val functions = with(lua) {
        luaUserdataTable<MutableEVec3> {
            functionSelf("copy") { vector ->
                toLuaUserdata(MutableEVec3(vector))
            }
            functionSelf2("set") { vector, other ->
                vector.set(other.checkVec3())
                NIL
            }
            functionSelf2("add") { vector, other ->
                val source = other.checkVec3()
                vector.mutateAdd(source.x, source.y, source.z)
                NIL
            }
            functionSelf2("sub") { vector, other ->
                vector.mutateSub(other.checkVec3())
                NIL
            }
            functionSelf2("mul") { vector, scalar ->
                val value = scalar.checknumber().tofloat()
                vector.x *= value
                vector.y *= value
                vector.z *= value
                NIL
            }
            functionSelf2("div") { vector, scalar ->
                val value = scalar.checknumber().tofloat()
                vector.mutateDiv(value, value, value)
                NIL
            }
            functionSelf("normalize") { vector ->
                vector.set(vector.normalize())
                NIL
            }
            functionSelf2("dot") { vector, other ->
                val source = other.checkVec3()
                luaValue((vector.x * source.x + vector.y * source.y + vector.z * source.z).toDouble())
            }
            functionSelf("length_squared") { vector ->
                luaValue((vector.x * vector.x + vector.y * vector.y + vector.z * vector.z).toDouble())
            }
            functionSelf("length") { vector -> luaValue(vector.length().toDouble()) }
            functionSelf("normalized") { vector -> toLuaUserdata(MutableEVec3(vector.normalize())) }
        }
    }

    private val operatorFunctions = with(lua) {
        luaTable {
            index { self, key ->
                when (key.tojstring()) {
                    "x" -> luaValue(self.checkVec3().x.toDouble())
                    "y" -> luaValue(self.checkVec3().y.toDouble())
                    "z" -> luaValue(self.checkVec3().z.toDouble())
                    else -> functions[key]
                }
            }
            newIndex { self, key, value ->
                when (key.tojstring()) {
                    "x" -> self.checkVec3().x = value.checknumber().tofloat()
                    "y" -> self.checkVec3().y = value.checknumber().tofloat()
                    "z" -> self.checkVec3().z = value.checknumber().tofloat()
                    else -> error("vec3 has no writable field '${key.tojstring()}'")
                }
            }
            function2("__add") { left, right ->
                val source = right.checkVec3()
                toLuaUserdata(
                    MutableEVec3(left.checkVec3()).also {
                        it.mutateAdd(source.x, source.y, source.z)
                    }
                )
            }
            function2("__sub") { left, right ->
                toLuaUserdata(
                    MutableEVec3(left.checkVec3()).also {
                        it.mutateSub(right.checkVec3())
                    }
                )
            }
            function1("__unm") { value ->
                toLuaUserdata(
                    MutableEVec3(value.checkVec3()).also {
                        it.x = -it.x
                        it.y = -it.y
                        it.z = -it.z
                    }
                )
            }
            function2("__mul") { left, right ->
                val (vector, scalar) = if (left.isnumber()) {
                    right.checkVec3() to left.checknumber().tofloat()
                } else {
                    left.checkVec3() to right.checknumber().tofloat()
                }
                toLuaUserdata(
                    MutableEVec3(vector).also {
                        it.x *= scalar
                        it.y *= scalar
                        it.z *= scalar
                    }
                )
            }
            function2("__div") { value, scalar ->
                val divisor = scalar.checknumber().tofloat()
                toLuaUserdata(
                    MutableEVec3(value.checkVec3()).also {
                        it.mutateDiv(divisor, divisor, divisor)
                    }
                )
            }
            function2("__eq") { left, right ->
                val a = left.checkVec3()
                val b = right.checkVec3()
                luaValue(a.x == b.x && a.y == b.y && a.z == b.z)
            }
            tostring { value ->
                val vector = value.checkVec3()
                "vec3(${vector.x}, ${vector.y}, ${vector.z})"
            }
        }
    }

    val library = with(lua) {
        luaTable {
            "operator_functions"(operatorFunctions)
            "functions"(functions)
            function3("new") { x, y, z ->
                toLuaUserdata(
                    MutableEVec3(
                        x.optdouble(0.0).toFloat(),
                        y.optdouble(0.0).toFloat(),
                        z.optdouble(0.0).toFloat()
                    )
                )
            }
        }
    }

    fun toLuaUserdata(vec: MutableEVec3): LuaUserdata {
        return LuaUserdata(vec)
            .also {
                it.setmetatable(operatorFunctions)
            }
    }
}

fun LuaValue.checkVec3() = checkuserdata() as MutableEVec3

context(lua: LuaScriptEngine)
fun MutableEVec3.toLuaUserdata(): LuaUserdata = lua.vec3Library.toLuaUserdata(this)
