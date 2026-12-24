package org.lain.engine.script.lua.library.text

import org.lain.engine.script.lua.checkUserdata
import org.lain.engine.script.lua.nullable
import org.lain.engine.script.lua.toList
import org.lain.engine.util.text.Fragment
import org.lain.engine.util.text.Literal
import org.lain.engine.util.text.TextNode
import org.lain.engine.util.text.TextStyle
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue

fun LuaTable.buildText(): Fragment {
    val children = mutableListOf<TextNode>()

    val initial = this["text"].nullable()?.tojstring()
    initial?.let { children.add(Literal(it)) }

    val siblings = this["children"].nullable()?.checktable()?.toList {
        it.toTextNode()
    }
    siblings?.let { children.addAll(it) }

    return Fragment(
        this["style"].nullable()?.toTextStyle() ?: TextStyle.EMPTY,
        this["kind"].nullable()?.tojstring(),
        children
    )
}

fun LuaValue.toTextNode() = if (this.istable()) {
    checktable().buildText()
} else if (this.isstring()) {
    Literal(tojstring())
} else {
    checkUserdata<TextNode>()
}