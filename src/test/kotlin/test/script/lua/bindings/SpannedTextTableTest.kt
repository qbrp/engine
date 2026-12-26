package org.lain.engine.test.script.lua.bindings

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.lain.engine.script.lua.checkUserdata
import org.lain.engine.script.lua.library.text.TextLibrary
import org.lain.engine.script.lua.library.text.SpanTypes
import org.lain.engine.script.lua.library.toLuaUserdata
import org.lain.engine.script.lua.library.text.toLuaUserdata
import org.lain.engine.test.support.LuaScriptEngineTestBase
import org.lain.engine.util.text.EditableSpannedText
import org.lain.engine.util.text.SpannedText
import org.lain.engine.util.text.TextSpan
import org.lain.engine.util.Color
import org.lain.engine.util.text.ClickEvent
import org.lain.engine.util.text.HoverEvent
import org.luaj.vm2.LuaError
import org.luaj.vm2.LuaValue

class SpannedTextTableTest : LuaScriptEngineTestBase() {
    @Test
    fun registryConnectsFactoriesFieldsAndFilteringForEverySpanType() {
        val lua = createLuaEngine("lua/script_results.lua")
        with(lua) {
            val color = Color.RED.toLuaUserdata()
            val click = ClickEvent.Copy("copy").toLuaUserdata()
            val hover = HoverEvent.ShowText("hint").toLuaUserdata()
            val arguments = mapOf(
                "colored" to color,
                "clickable" to click,
                "hoverable" to hover,
                "insertion" to LuaValue.valueOf("insert"),
                "shake" to LuaValue.valueOf(0.5),
            )
            val library = TextLibrary()
            val source = EditableSpannedText("abc")
            val text = source.toLuaUserdata()
            assertEquals(10, SpanTypes.entries.size)
            SpanTypes.entries.forEach { type ->
                val argument = arguments[type.name] ?: LuaValue.NIL
                val span = library.get(type.name).call(argument)
                val second = library.get(type.name).call(argument)
                val value = span.checkUserdata<TextSpan>()
                assertTrue(type.type.isInstance(value))
                assertTrue(value !== second.checkUserdata<TextSpan>())
                assertEquals(type.name, span.get("type").checkjstring())
                if (!argument.isnil()) {
                    assertEquals(argument, span.get(if (type.name == "shake") "factor" else "value"))
                }
                source.setSpan(value, 0, 3)
                val found = text.get("_spans").call(text, LuaValue.valueOf(type.name)).checktable()
                assertEquals(1, found.length())
                assertSame(value, found.get(1).checkUserdata<TextSpan>())
            }
        }
    }

    @Test
    fun supportsMutationInheritedQueriesAndIndependentSnapshots() {
        val lua = createLuaEngine("lua/script_results.lua")
        with(lua) {
            val source = EditableSpannedText("abcdef")
            val text = source.toLuaUserdata()
            val library = TextLibrary()
            val first = library.get("insertion").call(LuaValue.valueOf("same"))
            val second = library.get("insertion").call(LuaValue.valueOf("same"))
            val setSpan = text.get("set_span")
            setSpan.invoke(LuaValue.varargsOf(arrayOf(text, first, LuaValue.valueOf(1), LuaValue.valueOf(3))))
            setSpan.invoke(LuaValue.varargsOf(arrayOf(text, second, LuaValue.valueOf(3), LuaValue.valueOf(6))))

            val spans = text.get("_spans").call(text, LuaValue.valueOf("insertion")).checktable()
            assertEquals(2, spans.length())
            assertEquals(1, text.get("span_start").call(text, first).checkint())
            assertEquals(6, text.get("span_end").call(text, second).checkint())
            val at = text.get("spans_at").invoke(LuaValue.varargsOf(arrayOf(text, LuaValue.valueOf(1), LuaValue.valueOf(2)))).arg1().checktable()
            assertSame(first.checkUserdata<TextSpan>(), at.get(1).checkUserdata<TextSpan>())
            assertThrows<LuaError> { text.get("_spans").call(text, LuaValue.valueOf("unknown")) }

            val snapshot = text.get("immutable").call(text)
            assertTrue(snapshot.get("set_span").isnil())
            text.get("remove_span").call(text, first)
            source.insert(0, "XY")

            assertEquals(1, text.get("_spans").call(text, LuaValue.valueOf("insertion")).checktable().length())
            assertEquals(2, snapshot.get("_spans").call(snapshot, LuaValue.valueOf("insertion")).checktable().length())
            assertEquals(1, snapshot.get("span_start").call(snapshot, first).checkint())
            assertEquals("abcdef", snapshot.checkUserdata<SpannedText>().toString())
        }
    }
}
