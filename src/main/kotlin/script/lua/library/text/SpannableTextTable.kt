package org.lain.engine.script.lua.library.text

import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.LuaUserdataType
import org.lain.engine.script.lua.NIL
import org.lain.engine.script.lua.checkUserdata
import org.lain.engine.util.text.ImmutableSpannedText
import org.lain.engine.util.text.SpannableText
import org.lain.engine.util.text.TextSpan

context(lua: LuaScriptEngine)
fun SpannableTextUserdataType() = LuaUserdataType<SpannableText> {
    functionSelf4("set_span") { self, span, start, end ->
        self.setSpan(span.checkUserdata<TextSpan>(), start.checkint(), end.checkint())
        NIL
    }
    functionSelf2("remove_span") { self, span ->
        self.removeSpan(span.checkUserdata<TextSpan>())
        NIL
    }
    functionSelf("immutable") { self ->
        ImmutableSpannedText(self).toLuaUserdata()
    }
    indexSelf { _, key -> lua.spannedTextUserdataType.metaTable.rawget(key) }
}
