package org.lain.engine.test.lua

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Test
import org.lain.engine.script.lua.library.text.coerceToLua
import org.lain.engine.script.lua.loadScript
import org.lain.engine.util.text.Fragment
import org.lain.engine.util.text.Literal
import org.lain.engine.util.text.TextStyle
import org.lain.engine.util.text.asString
import org.lain.engine.util.text.visitTextStyled
import java.awt.Color

class TextBuilderTest : LuaScriptEngineTestBase() {
    @Test
    fun buildsLoocMessageFromDraftsAndStyledTextNode() {
        val lua = createLuaEngine("lua/text_builder.lua")
        val build = lua.globals.loadScript(lua.entrypoint).call().checkfunction()
        val originalStyle = TextStyle(color = Color.GREEN, italic = true)
        val content = Fragment(
            style = originalStyle,
            kind = "content",
            children = listOf(Literal("Привет")),
        )

        val result = with(lua) { build.call(content.coerceToLua()) }
        val node = assertInstanceOf(Fragment::class.java, result.checkuserdata())

        assertEquals("(( ʟПривет ))", node.asString())
        assertEquals(TextStyle(color = Color(0xc9c9ff)), node.style)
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
                "(( " to TextStyle(color = Color(0xc9c9ff)),
                "ʟ" to TextStyle(color = Color(0xc9c9ff), bold = true),
                "Привет" to TextStyle(color = Color(0xa0a0cc), italic = true),
                " ))" to TextStyle(color = Color(0xc9c9ff)),
            ),
            runs,
        )
    }
}
