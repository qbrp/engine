package org.lain.engine.script.lua.library.text

import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.LuaUserdataType
import org.lain.engine.script.lua.NIL
import org.lain.engine.script.lua.checkUserdata
import org.lain.engine.script.lua.library.checkColor
import org.lain.engine.script.lua.library.toLuaUserdata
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
fun TextStyle.toLuaUserdata(): LuaUserdata = lua.textStyleUserdataType.newInstance(this)

context(lua: LuaScriptEngine)
fun ClickEvent.toLuaUserdata() = lua.clickEventUserdataType.newInstance(this)

context(lua: LuaScriptEngine)
fun HoverEvent.toLuaUserdata() = lua.hoverEventUserdataType.newInstance(this)

fun LuaTable.toTextStyle() = TextStyle(
    color = get("color").nullable()?.checkColor(),
    bold = get("bold").nullable()?.checkboolean(),
    italic = get("italic").nullable()?.checkboolean(),
    underlined = get("underlined").nullable()?.checkboolean(),
    strikethrough = get("strikethrough").nullable()?.checkboolean(),
    obfuscated = get("obfuscated").nullable()?.checkboolean(),
    clickEvent = get("click_event").nullable()?.checkUserdata<ClickEvent>(),
    hoverEvent = get("hover_event").nullable()?.checkUserdata<HoverEvent>(),
    insertion = get("insertion").nullable()?.checkjstring(),
)

fun LuaValue.toTextStyle() = if (istable()) {
    checktable().toTextStyle()
} else {
    checkUserdata<TextStyle>()
}

context(lua: LuaScriptEngine)
fun TextStyleUserdataType() = LuaUserdataType {
    functionSelf2("with") { self, styleL ->
        val style = styleL.toTextStyle()
        style.applyTo(self).toLuaUserdata()
    }

    indexSelf { self, key ->
        when (key.tojstring()) {
            "color" -> self.color?.toLuaUserdata() ?: NIL
            "bold" -> self.bold?.luaBool() ?: NIL
            "italic" -> self.italic?.luaBool() ?: NIL
            "underlined" -> self.underlined?.luaBool() ?: NIL
            "strikethrough" -> self.strikethrough?.luaBool() ?: NIL
            "obfuscated" -> self.obfuscated?.luaBool() ?: NIL
            "click_event" -> self.clickEvent?.toLuaUserdata() ?: NIL
            "hover_event" -> self.hoverEvent?.toLuaUserdata() ?: NIL
            "insertion" -> self.insertion?.luaStr() ?: NIL
            else -> NIL
        }
    }
}

context(lua: LuaScriptEngine)
fun ClickEventLibrary() = luaTable {
    function1("open_url") { value ->
        ClickEvent.OpenUrl(value.checkjstring()).toLuaUserdata()
    }
    function1("run_command") { value ->
        ClickEvent.RunCommand(value.checkjstring()).toLuaUserdata()
    }
    function1("suggest_command") { value ->
        ClickEvent.SuggestCommand(value.checkjstring()).toLuaUserdata()
    }
    function1("copy") { value ->
        ClickEvent.Copy(value.checkjstring()).toLuaUserdata()
    }
}

context(lua: LuaScriptEngine)
fun HoverEventLibrary() = luaTable {
    function1("show_text") { value ->
        HoverEvent.ShowText(value.checkjstring()).toLuaUserdata()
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
