package org.lain.engine.script.lua.library.text

import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.LuaUserdataType
import org.lain.engine.script.lua.NIL
import org.lain.engine.script.lua.luaStr
import org.lain.engine.script.lua.oneArgFunction
import org.lain.engine.script.lua.toLuaTable
import org.lain.engine.util.text.Dynamic
import org.lain.engine.util.text.Fragment
import org.lain.engine.util.text.Literal
import org.lain.engine.util.text.TextNode
import org.lain.engine.util.text.spanned
import org.lain.engine.util.text.string
import org.lain.engine.util.text.split
import org.lain.engine.util.text.walk
import org.lain.engine.util.text.withStyle
import org.luaj.vm2.LuaUserdata

context(lua: LuaScriptEngine)
fun TextNode.toLuaUserdata(): LuaUserdata = when (this) {
    is Literal -> lua.literalUserdataType.newInstance(this)
    is Fragment -> lua.fragmentUserdataType.newInstance(this)
    is Dynamic -> lua.dynamicUserdataType.newInstance(this)
}

context(lua: LuaScriptEngine)
fun TextNodeUserdataType() = LuaUserdataType<TextNode> {
    functionSelf2("walk") { self, consumerL ->
        val consumer = consumerL.checkfunction()
        self.walk { consumer.call(it.toLuaUserdata()).checkboolean() }
        NIL
    }
    functionSelf2("split") { self, delimiter ->
        self.split(delimiter.checkjstring()).toLuaTable { it.toLuaUserdata() }
    }
    functionSelf("string") { self ->
        self.string().luaStr()
    }
    functionSelf("spanned") { self ->
        self.spanned().toLuaUserdata()
    }
    functionSelf2("with_style") { self, styleL ->
        self.withStyle(styleL.toTextStyle()).toLuaUserdata()
    }
    indexSelf { _, _ -> NIL }
}

context(lua: LuaScriptEngine)
fun LiteralUserdataType() = LuaUserdataType<Literal> {
    indexSelf { self, key ->
        when (key.tojstring()) {
            "text" -> self.text.luaStr()
            else -> lua.textNodeUserdataType.metaTable.rawget(key)
        }
    }
}

context(lua: LuaScriptEngine)
fun FragmentUserdataType() = LuaUserdataType<Fragment> {
    indexSelf { self, key ->
        when (key.tojstring()) {
            "style" -> self.style.toLuaUserdata()
            "children" -> self.children.toLuaTable { it.toLuaUserdata() }
            "kind" -> self.kind?.luaStr() ?: NIL
            else -> lua.textNodeUserdataType.metaTable.rawget(key)
        }
    }
}

context(lua: LuaScriptEngine)
fun DynamicUserdataType() = LuaUserdataType<Dynamic> {
    indexSelf { self, key ->
        when (key.tojstring()) {
            "resolve" -> oneArgFunction { _ -> self.resolve().toLuaUserdata() }
            else -> lua.textNodeUserdataType.metaTable.rawget(key)
        }
    }
}
