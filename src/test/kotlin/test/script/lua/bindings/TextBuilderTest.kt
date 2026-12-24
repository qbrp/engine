package org.lain.engine.test.script.lua.bindings

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Test
import org.lain.engine.script.lua.library.text.toLuaUserdata
import org.lain.engine.script.lua.loadScript
import org.lain.engine.test.support.LuaScriptEngineTestBase
import org.lain.engine.util.Color
import org.lain.engine.util.text.Fragment
import org.lain.engine.util.text.Literal
import org.lain.engine.util.text.TextStyle
import org.lain.engine.util.text.asString
import org.lain.engine.util.text.visitTextStyled

class TextBuilderTest : LuaScriptEngineTestBase() {
    @Test
    fun buildsLoocMessageFromDraftsAndStyledTextNode() {
        val lua = createLuaEngine("lua/text_builder.lua")
        val build = lua.globals.loadScript(lua.entrypoint).call().checkfunction()
        val originalStyle = TextStyle(color = Color(0, 255, 0), italic = true)
        val content = Fragment(
            style = originalStyle,
            kind = "content",
            children = listOf(Literal("Привет")),
        )

        val result = with(lua) { build.call(content.toLuaUserdata()) }
        val node = assertInstanceOf(Fragment::class.java, result.checkuserdata())

        assertEquals("(( ʟПривет ))", node.asString())
        assertEquals(TextStyle(color = Color(0xc9c9ff, false)), node.style)
        assertEquals(listOf("(( ", "ʟ", "Привет", " ))"), node.children.map { it.asString() })
        val styledContent = assertInstanceOf(Fragment::class.java, node.children[2])
        assertEquals("content", styledContent.kind)
        assertEquals(originalStyle, content.style)

        val runs = mutableListOf<Pair<String, TextStyle>>()
        node.visitTextStyled { text, style ->
            runs.add(text to style)
            true
        }
        assertEquals(
            listOf(
                "(( " to TextStyle(color = Color(0xc9c9ff, false)),
                "ʟ" to TextStyle(color = Color(0xc9c9ff, false), bold = true),
                "Привет" to TextStyle(color = Color(0xa0a0cc, false), italic = true),
                " ))" to TextStyle(color = Color(0xc9c9ff, false)),
            ),
            runs,
        )
    }
}
