package org.lain.engine.test.util.text

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.lain.engine.util.Color
import org.lain.engine.util.text.Fragment
import org.lain.engine.util.text.Literal
import org.lain.engine.util.text.TextSpan
import org.lain.engine.util.text.TextStyle
import org.lain.engine.util.text.spanned

class TextSpannedConversionTest {
    @Test
    fun keepsStyledFragmentRangesAfterPrefixAndBeforeSuffix() {
        val node = Fragment(children = listOf(
            Literal("<"),
            Fragment(TextStyle(color = Color.RED), children = listOf(Literal("Д"))),
            Fragment(TextStyle(color = Color.BLUE), children = listOf(Literal("эн"))),
            Literal("> message"),
        ))

        val text = node.spanned()
        val spans = text.spans.filterIsInstance<TextSpan.Colored>()
            .sortedBy { text.getSpanStart(it) }

        assertEquals("<Дэн> message", text.toString())
        assertEquals(listOf(Color.RED, Color.BLUE), spans.map { it.value })
        assertEquals(listOf(1 to 2, 2 to 4), spans.map {
            text.getSpanStart(it) to text.getSpanEnd(it)
        })
    }
}
