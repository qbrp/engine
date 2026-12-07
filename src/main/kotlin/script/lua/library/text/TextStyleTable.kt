package org.lain.engine.script.lua.library.text

import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.LuaUserdataType
import org.lain.engine.script.lua.NIL
import org.lain.engine.script.lua.asUserdataOrThrow
import org.lain.engine.script.lua.library.asColor
import org.lain.engine.script.lua.library.luaColor
import org.lain.engine.script.lua.luaBool
import org.lain.engine.script.lua.luaStr
import org.lain.engine.script.lua.luaTable
import org.lain.engine.script.lua.nullable
import org.lain.engine.util.text.ClickEvent
import org.lain.engine.util.text.HoverEvent
import org.lain.engine.util.text.TextStyle
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaUserdata
import org.luaj.vm2.LuaValue

context(lua: LuaScriptEngine)
fun TextStyle.coerceToLua(): LuaUserdata = lua.textStyleUserdataType.newInstance(this)

context(lua: LuaScriptEngine)
fun ClickEvent.coerceToLua() = lua.clickEventUserdataType.newInstance(this)

context(lua: LuaScriptEngine)
fun HoverEvent.coerceToLua() = lua.hoverEventUserdataType.newInstance(this)

fun LuaTable.toTextStyle() = TextStyle(
    color = get("color").nullable()?.asColor(),
    bold = get("bold").nullable()?.checkboolean(),
    italic = get("italic").nullable()?.checkboolean(),
    underlined = get("underlined").nullable()?.checkboolean(),
    strikethrough = get("strikethrough").nullable()?.checkboolean(),
    obfuscated = get("obfuscated").nullable()?.checkboolean(),
    clickEvent = get("click_event").nullable()?.asUserdataOrThrow<ClickEvent>(),
    hoverEvent = get("hover_event").nullable()?.asUserdataOrThrow<HoverEvent>(),
    insertion = get("insertion").nullable()?.checkjstring(),
)

fun LuaValue.getOrCreateTextStyle() = if (istable()) {
    checktable().toTextStyle()
} else {
    asUserdataOrThrow<TextStyle>()
}

context(lua: LuaScriptEngine)
fun TextStyleUserdataType() = LuaUserdataType {
    functionSelf2("with") { self, styleL ->
        val style = styleL.getOrCreateTextStyle()
        style.applyTo(self).coerceToLua()
    }

    indexSelf { self, key ->
        when (key.tojstring()) {
            "color" -> self.color?.luaColor() ?: NIL
            "bold" -> self.bold?.luaBool() ?: NIL
            "italic" -> self.italic?.luaBool() ?: NIL
            "underlined" -> self.underlined?.luaBool() ?: NIL
            "strikethrough" -> self.strikethrough?.luaBool() ?: NIL
            "obfuscated" -> self.obfuscated?.luaBool() ?: NIL
            "click_event" -> self.clickEvent?.coerceToLua() ?: NIL
            "hover_event" -> self.hoverEvent?.coerceToLua() ?: NIL
            "insertion" -> self.insertion?.luaStr() ?: NIL
            else -> NIL
        }
    }
}

context(lua: LuaScriptEngine)
fun ClickEventLibrary() = luaTable {
    function1("open_url") { value ->
        ClickEvent.OpenUrl(value.checkjstring()).coerceToLua()
    }
    function1("run_command") { value ->
        ClickEvent.RunCommand(value.checkjstring()).coerceToLua()
    }
    function1("suggest_command") { value ->
        ClickEvent.SuggestCommand(value.checkjstring()).coerceToLua()
    }
    function1("copy") { value ->
        ClickEvent.Copy(value.checkjstring()).coerceToLua()
    }
}

context(lua: LuaScriptEngine)
fun HoverEventLibrary() = luaTable {
    function1("show_text") { value ->
        HoverEvent.ShowText(value.checkjstring()).coerceToLua()
    }
}

context(lua: LuaScriptEngine)
fun ClickEventUserdataType() = LuaUserdataType<ClickEvent> {
    indexSelf { self, key ->
        when (key.tojstring()) {
            "type" -> self.type.luaStr()
            "value" -> self.value.luaStr()
            else -> NIL
        }
    }
}

context(lua: LuaScriptEngine)
fun HoverEventUserdataType() = LuaUserdataType<HoverEvent> {
    indexSelf { self, key ->
        when (key.tojstring()) {
            "type" -> self.type.luaStr()
            "value" -> self.value.luaStr()
            else -> NIL
        }
    }
}
