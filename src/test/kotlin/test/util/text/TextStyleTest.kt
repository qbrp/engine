package org.lain.engine.test.util.text

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import org.lain.engine.util.Color
import org.lain.engine.util.text.ClickEvent
import org.lain.engine.util.text.HoverEvent
import org.lain.engine.util.text.TextStyle

class TextStyleTest {
    @Test
    fun applyToUsesOwnValuesAndInheritsUnsetValues() {
        val parent = TextStyle(
            color = Color.RED,
            bold = true,
            italic = true,
            underlined = false,
            strikethrough = true,
            obfuscated = false,
            clickEvent = ClickEvent.RunCommand("/parent"),
            hoverEvent = HoverEvent.ShowText("parent"),
            insertion = "parent",
        )
        val child = TextStyle(
            color = Color.BLUE,
            bold = false,
            underlined = true,
            obfuscated = true,
            clickEvent = ClickEvent.SuggestCommand("/child"),
            insertion = "",
        )

        assertEquals(
            TextStyle(
                color = Color.BLUE,
                bold = false,
                italic = true,
                underlined = true,
                strikethrough = true,
                obfuscated = true,
                clickEvent = ClickEvent.SuggestCommand("/child"),
                hoverEvent = HoverEvent.ShowText("parent"),
                insertion = "",
            ),
            child.applyTo(parent),
        )
        assertEquals(parent, parent.applyTo(child))
    }

    @Test
    fun applyToReturnsTheOtherStyleWhenEitherIsTheEmptySingleton() {
        val style = TextStyle(bold = false)

        assertSame(style, TextStyle.EMPTY.applyTo(style))
        assertSame(style, style.applyTo(TextStyle.EMPTY))
        assertEquals(style, TextStyle().applyTo(style))
    }
}
