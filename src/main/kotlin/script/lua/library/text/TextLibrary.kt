package org.lain.engine.script.lua.library.text

import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.luaTable
import org.lain.engine.script.lua.nullable
import org.lain.engine.util.text.Literal
import org.lain.engine.util.text.TextStyle
import org.lain.engine.util.text.parseTextNode

context(lua: LuaScriptEngine)
fun TextLibrary() = luaTable {
    "text_node"(lua.textNodeUserdataType.metaTable)
    "click_event"(ClickEventLibrary())
    "hover_event"(HoverEventLibrary())

    function1("literal") { text ->
        Literal(text.checkjstring()).toLuaUserdata()
    }

    function1("mini_message") { text ->
        text.checkjstring().parseTextNode().toLuaUserdata()
    }

    function1("style") { options ->
        (options.nullable()?.checktable()?.toTextStyle() ?: TextStyle.EMPTY).toLuaUserdata()
    }

    function1("build") { draft ->
        draft.checktable().buildText().toLuaUserdata()
    }
}
