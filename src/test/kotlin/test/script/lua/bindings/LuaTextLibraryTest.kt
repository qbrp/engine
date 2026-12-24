package org.lain.engine.test.script.lua.bindings

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.lain.engine.data.ObjectRef
import org.lain.engine.script.lua.LuaScriptEngine
import org.lain.engine.script.lua.library.text.toLuaUserdata
import org.lain.engine.script.lua.loadScript
import org.lain.engine.script.lua.toList
import org.lain.engine.script.lua.toLuaValue
import org.lain.engine.test.support.LuaScriptEngineTestBase
import org.lain.engine.util.Color
import org.lain.engine.util.text.ClickEvent
import org.lain.engine.util.text.Dynamic
import org.lain.engine.util.text.Fragment
import org.lain.engine.util.text.HoverEvent
import org.lain.engine.util.text.Literal
import org.lain.engine.util.text.TextNode
import org.lain.engine.util.text.TextStyle
import org.lain.engine.util.text.asString
import org.luaj.vm2.LuaTable

class LuaTextLibraryTest : LuaScriptEngineTestBase() {
    private lateinit var lua: LuaScriptEngine
    private lateinit var functions: LuaTable

    @BeforeEach
    fun setUp() {
        lua = createLuaEngine("lua/text_library.lua")
        functions = lua.globals.loadScript(lua.entrypoint).call().checktable()
    }

    @Test
    fun createsLiteralWithInheritedTextMethods() {
        val result = functions.get("literal").call()

        assertEquals(Literal("Привет, мир"), result.checkuserdata())
    }

    @Test
    fun parsesMiniMessageFromLua() {
        val result = functions.get("mini_message").call()
        val node = result.checkuserdata(TextNode::class.java) as TextNode

        assertEquals("Привет мир", node.asString())
    }

    @Test
    fun walksNestedAndDynamicNodesAndStopsOnFalse() = with(lua) {
        val node = Fragment(
            kind = "root",
            children = listOf(
                Literal("first"),
                Fragment(kind = "nested", children = listOf(Dynamic(Unit) { Literal("dynamic") })),
                Literal("last"),
            ),
        )

        val visited = functions.get("walk").call(node.toLuaUserdata()).checktable().toList { it.checkjstring() }

        assertEquals(listOf("root", "first", "nested", "dynamic", "last"), visited)
    }

    @Test
    fun exposesStyleAndEventUserdataWithoutLosingUnsetOrFalseValues() = with(lua) {
        val node = Fragment(
            style = TextStyle(
                color = Color(12, 34, 56, 78),
                bold = false,
                italic = true,
                underlined = false,
                strikethrough = true,
                obfuscated = false,
                clickEvent = ClickEvent.RunCommand("/test"),
                hoverEvent = HoverEvent.ShowText("Подсказка"),
                insertion = "Вставка",
            ),
            kind = "styled",
            children = listOf(Fragment(), Literal("text")),
        )

        assertSame(node, functions.get("style").call(node.toLuaUserdata()).checkuserdata())
    }

    @Test
    fun createsStylesAndMergesOverridesWithoutMutatingOriginal() {
        val result = functions.get("create_styles").call().checktable()

        assertEquals(
            TextStyle(
                color = Color(12, 34, 56, 78),
                bold = false,
                italic = true,
                underlined = false,
                strikethrough = true,
                obfuscated = false,
                clickEvent = ClickEvent.RunCommand("/test"),
                hoverEvent = HoverEvent.ShowText("Подсказка"),
                insertion = "Вставка",
            ),
            result.get(1).checkuserdata(),
        )
        val updated = TextStyle(
            color = Color(1, 2, 3),
            bold = true,
            italic = false,
            underlined = true,
            strikethrough = false,
            obfuscated = true,
            clickEvent = ClickEvent.Copy("copy"),
            hoverEvent = HoverEvent.ShowText("Другая подсказка"),
            insertion = "",
        )
        assertEquals(updated, result.get(2).checkuserdata())
        assertEquals(updated.copy(bold = false), result.get(3).checkuserdata())
        assertSame(TextStyle.EMPTY, result.get(4).checkuserdata())
        assertEquals(updated, result.get(5).checkuserdata())
    }

    @Test
    fun resolvesDynamicTextLazilyAndReturnsTypedNodes() = with(lua) {
        var resolutions = 0
        val node = Dynamic(Unit) {
            resolutions++
            Literal("resolved")
        }
        val value = node.toLuaUserdata()
        assertEquals(0, resolutions)

        val result = functions.get("resolve").call(value)

        assertEquals(Literal("resolved"), result.checkuserdata())
        assertEquals(1, resolutions)
    }

    @Test
    fun preservesTextStyleAndEventBindingsThroughDynamicValue() = with(lua) {
        val style = TextStyle(
            clickEvent = ClickEvent.Copy("copy"),
            hoverEvent = HoverEvent.ShowText("hover"),
        )
        val values = listOf(
            Fragment(style = style, children = listOf(Literal("text"))).toLuaUserdata(),
            Literal("text").toLuaUserdata(),
            Dynamic(Unit) { Literal("text") }.toLuaUserdata(),
            style.toLuaUserdata(),
            style.clickEvent!!.toLuaUserdata(),
            style.hoverEvent!!.toLuaUserdata(),
            ClickEvent.OpenUrl("https://example.com").toLuaUserdata(),
            ClickEvent.SuggestCommand("/suggest").toLuaUserdata(),
        )

        for (original in values) {
            val restored = ObjectRef(original.checkuserdata()).toLuaValue()

            assertSame(original.checkuserdata(), restored.checkuserdata())
            assertSame(original.getmetatable(), restored.getmetatable())
        }
    }
}
