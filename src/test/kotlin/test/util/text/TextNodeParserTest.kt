package org.lain.engine.test.util.text

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.lain.engine.util.Color
import org.lain.engine.util.text.ClickEvent
import org.lain.engine.util.text.Fragment
import org.lain.engine.util.text.HoverEvent
import org.lain.engine.util.text.Literal
import org.lain.engine.util.text.TextNode
import org.lain.engine.util.text.TextStyle
import org.lain.engine.util.text.asString
import org.lain.engine.util.text.parseTextNode
import org.lain.engine.util.text.visitTextStyled

class TextNodeParserTest {
    @Test
    fun parsesPlainEmptyEscapedAndUnknownText() {
        assertEquals(Literal(""), "".parseTextNode())
        assertEquals(Literal("Привет, мир 👋"), "Привет, мир 👋".parseTextNode())
        assertEquals("<red>text", "\\<red>text".parseTextNode().asString())
        assertEquals("<unknown>text</unknown>", "<unknown>text</unknown>".parseTextNode().asString())
        assertEquals("before <unfinished", "before <unfinished".parseTextNode().asString())
        assertEquals("one\ntwo", "one<newline>two".parseTextNode().asString())
    }

    @Test
    fun preservesNestedColorScopesAndRestoresParentStyle() {
        val node = "<red>outer <blue>inner</blue> outer</red> plain".parseTextNode()

        assertEquals("outer inner outer plain", node.asString())
        assertEquals(
            listOf(
                "outer " to TextStyle(color = Color(0xff5555, false)),
                "inner" to TextStyle(color = Color(0x5555ff, false)),
                " outer" to TextStyle(color = Color(0xff5555, false)),
                " plain" to TextStyle.EMPTY,
            ),
            node.runs(),
        )
    }

    @Test
    fun supportsHexColorsDecorationAliasesAndExplicitFalse() {
        val input = "<#123abc><b>bold <bold:false><i><u><st><obf>other</obf></st></u></i></bold> bold</b></#123abc>"
        val node = input.parseTextNode()

        assertEquals("bold other bold", node.asString())
        assertEquals(
            listOf(
                "bold " to TextStyle(color = Color(0x123abc, false), bold = true),
                "other" to TextStyle(
                    color = Color(0x123abc, false),
                    bold = false,
                    italic = true,
                    underlined = true,
                    strikethrough = true,
                    obfuscated = true,
                ),
                " bold" to TextStyle(color = Color(0x123abc, false), bold = true),
            ),
            node.runs(),
        )
    }

    @Test
    fun resetEndsFormattingAndUnclosedTagsContinueToTheEnd() {
        val runs = "<red><bold>styled<reset>plain <blue>tail".parseTextNode().runs()

        assertEquals(
            listOf(
                "styled" to TextStyle(color = Color(0xff5555, false), bold = true),
                "plain " to TextStyle.EMPTY,
                "tail" to TextStyle(color = Color(0x5555ff, false)),
            ),
            runs,
        )
    }

    @Test
    fun mapsClickHoverAndInsertionEvents() {
        val input = "<click:run_command:'/say a:b'><hover:show_text:'<yellow>Подсказка'>" +
            "<insert:'a:b'>click</insert></hover></click>"

        assertEquals(
            listOf(
                "click" to TextStyle(
                    clickEvent = ClickEvent.RunCommand("/say a:b"),
                    hoverEvent = HoverEvent.ShowText("Подсказка"),
                    insertion = "a:b",
                ),
            ),
            input.parseTextNode().runs(),
        )
        for ((action, expected) in listOf(
            "open_url" to ClickEvent.OpenUrl("value"),
            "suggest_command" to ClickEvent.SuggestCommand("value"),
            "copy_to_clipboard" to ClickEvent.Copy("value"),
        )) {
            val parsed = "<click:$action:'value'>text</click>".parseTextNode()
            assertEquals(expected, parsed.runs().single().second.clickEvent)
        }
    }

    @Test
    fun supportsGradientsWithoutChangingText() {
        val node = "<gradient:#ff0000:#0000ff>AB</gradient>".parseTextNode()

        assertEquals("AB", node.asString())
        assertEquals(
            listOf("A" to TextStyle(color = Color(255, 0, 0)), "B" to TextStyle(color = Color(0, 0, 255))),
            node.runs(),
        )
    }

    @Test
    fun retainsFragmentStructureAndUnsetProperties() {
        val node = assertInstanceOf(Fragment::class.java, "<red>a<bold>b</bold></red>".parseTextNode())

        assertEquals(TextStyle(color = Color(0xff5555, false)), node.style)
        val nested = assertInstanceOf(Fragment::class.java, node.children.last())
        assertEquals(TextStyle(bold = true), nested.style)
        assertEquals(listOf(Literal("b")), nested.children)
    }

    @Test
    fun unsupportedTagsRemainLiteralAndUnsupportedEventsAreRejected() {
        assertEquals("<key:key.jump>", "<key:key.jump>".parseTextNode().asString())
        assertThrows(IllegalArgumentException::class.java) {
            "<click:change_page:'1'>text</click>".parseTextNode()
        }
        assertThrows(IllegalArgumentException::class.java) {
            "<hover:show_item:'minecraft:stone'>text</hover>".parseTextNode()
        }
    }

    private fun TextNode.runs(): List<Pair<String, TextStyle>> = buildList {
        visitTextStyled { text, style ->
            if (text.isNotEmpty()) add(text to style)
            true
        }
    }
}
