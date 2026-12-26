package org.lain.engine.script.lua.library.text

import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.LuaUserdataType
import org.lain.engine.script.lua.NIL
import org.lain.engine.script.lua.checkUserdata
import org.lain.engine.script.lua.luaNum
import org.lain.engine.script.lua.nullable
import org.lain.engine.script.lua.toLuaTable
import org.lain.engine.util.text.SpannableText
import org.lain.engine.util.text.SpannedText
import org.lain.engine.util.text.TextSpan
import org.luaj.vm2.LuaError
import org.luaj.vm2.LuaUserdata
import org.luaj.vm2.LuaValue

context(lua: LuaScriptEngine)
fun SpannedText.toLuaUserdata(): LuaUserdata = when (this) {
    is SpannableText -> lua.spannableTextUserdataType.newInstance(this)
    else -> lua.spannedTextUserdataType.newInstance(this)
}

context(lua: LuaScriptEngine)
fun SpannedTextUserdataType() = LuaUserdataType<SpannedText> {
    functionSelf2("spans") { self, type ->
        val spanType = type.checkSpanType()
        self.getSpans().filter { spanType.isInstance(it) }.toLuaTable { it.toLuaUserdata() }
    }
    functionSelf4("spans_at") { self, start, end, type ->
        val startIndex = start.checkint()
        val endIndex = end.checkint()
        if (startIndex < 0 || endIndex < startIndex || endIndex > self.length) {
            throw LuaError("Invalid span range [$startIndex, $endIndex) for text length ${self.length}")
        }
        self.getSpans(startIndex, endIndex, type.nullable()?.checkSpanType() ?: TextSpan::class)
            .toLuaTable { it.toLuaUserdata() }
    }
    functionSelf2("span_start") { self, span ->
        self.getSpanStart(span.checkUserdata<TextSpan>()).luaNum()
    }
    functionSelf2("span_end") { self, span ->
        self.getSpanEnd(span.checkUserdata<TextSpan>()).luaNum()
    }
    indexSelf { _, _ -> NIL }
}

private fun LuaValue.checkSpanType() = SpanTypes.get(checkjstring()).type
