package org.lain.engine.script.lua.library

import net.minecraft.ChatFormatting
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.LuaUserdataType
import org.lain.engine.script.lua.NIL
import org.lain.engine.script.lua.luaNum
import org.lain.engine.script.lua.luaStr
import org.lain.engine.script.lua.luaTable
import org.luaj.vm2.LuaError
import org.luaj.vm2.LuaUserdata
import org.luaj.vm2.LuaValue
import org.luaj.vm2.Varargs
import org.lain.engine.util.Color
import java.util.Locale

context(lua: LuaScriptEngine)
fun ColorUserdataType() = LuaUserdataType<Color> {
    functionSelf2("with_alpha") { self, alpha ->
        Color(self.red, self.green, self.blue, alpha.colorInt("alpha")).toLuaUserdata()
    }
    // Старое имя сохраняем для уже установленных пользовательских скриптов.
    for (name in listOf("with_alpha_f", "with_alphaf")) {
        functionSelf2(name) { self, alpha ->
            val value = alpha.colorFloat("alpha")
            Color(self.red, self.green, self.blue, (value * 255f + 0.5f).toInt()).toLuaUserdata()
        }
    }

    indexSelf { self, key ->
        when (key.tojstring()) {
            "red" -> self.red.luaNum()
            "green" -> self.green.luaNum()
            "blue" -> self.blue.luaNum()
            "alpha" -> self.alpha.luaNum()
            "rgb" -> self.rgb.luaNum()
            else -> NIL
        }
    }
}

context(lua: LuaScriptEngine)
fun ColorLibrary() = luaTable {
    for (formatting in ChatFormatting.entries) {
        val rgb = formatting.color ?: continue
        formatting.name.lowercase(Locale.ROOT)(Color(rgb, false).toLuaUserdata())
    }

    function4("rgb") { red, green, blue, alpha ->
        Color(
            red.colorInt("red"),
            green.colorInt("green"),
            blue.colorInt("blue"),
            if (alpha.isnil()) 255 else alpha.colorInt("alpha"),
        ).toLuaUserdata()
    }

    function4("rgbf") { red, green, blue, alpha ->
        Color(
            red.colorFloat("red"),
            green.colorFloat("green"),
            blue.colorFloat("blue"),
            if (alpha.isnil()) 1f else alpha.colorFloat("alpha"),
        ).toLuaUserdata()
    }

    functionV("parse_hex") { strL ->
        val result = runCatching { Color(Integer.parseInt(strL.arg1().tojstring(), 16), false) }
        LuaValue.varargsOf(
            arrayOf(
                result.getOrNull()?.toLuaUserdata() ?: NIL,
                result.exceptionOrNull()?.message?.luaStr() ?: NIL
            )
        )
    }
}

context(lua: LuaScriptEngine)
fun Color.toLuaUserdata(): LuaUserdata = lua.colorUserdataType.newInstance(this)

fun LuaValue.checkColor(): Color = checkuserdata(Color::class.java) as Color

private fun LuaValue.colorInt(channel: String): Int {
    if (!isint()) throw LuaError("$channel must be an integer from 0 to 255")
    return checkint().also {
        if (it !in 0..255) throw LuaError("$channel must be an integer from 0 to 255")
    }
}

private fun LuaValue.colorFloat(channel: String): Float {
    val value = checkdouble()
    if (!value.isFinite() || value !in 0.0..1.0) {
        throw LuaError("$channel must be a finite number from 0 to 1")
    }
    return value.toFloat()
}
