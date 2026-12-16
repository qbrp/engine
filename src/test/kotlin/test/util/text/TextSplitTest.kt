package org.lain.engine.test.util.text

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Test
import org.lain.engine.util.Color
import org.lain.engine.util.text.Dynamic
import org.lain.engine.util.text.Fragment
import org.lain.engine.util.text.Literal
import org.lain.engine.util.text.TextStyle
import org.lain.engine.util.text.asString
import org.lain.engine.util.text.split

class TextSplitTest {
    @Test
    fun preservesNestedFragmentsWhenDelimiterSpansChildren() {
        val nested = Fragment(
            style = TextStyle(bold = false),
            kind = "nested",
            children = listOf(Literal(":right::"), Literal("tail")),
        )
        val root = Fragment(
            style = TextStyle(color = Color.RED, bold = true),
            kind = "root",
            children = listOf(Literal("left:"), nested),
        )

        assertEquals(
            listOf(
                root.copy(children = listOf(Literal("left"))),
                root.copy(children = listOf(nested.copy(children = listOf(Literal("right"))))),
                root.copy(children = listOf(nested.copy(children = listOf(Literal("tail"))))),
            ),
            root.split("::"),
        )
    }

    @Test
    fun preservesEmptyPartsAndRootMetadata() {
        val root = Fragment(
            style = TextStyle(italic = true),
            kind = "root",
            children = listOf(Literal("::a::::")),
        )
        val empty = root.copy(children = emptyList())

        assertEquals(
            listOf(empty, root.copy(children = listOf(Literal("a"))), empty, empty),
            root.split("::"),
        )
        assertEquals(listOf("", "a", "b", ""), Literal("ab").split("").map { it.asString() })
        assertEquals(listOf(Literal("")), Literal("").split(","))
        val literal = Literal("unchanged")
        assertSame(literal, literal.split(",").single())
    }

    @Test
    fun resolvesDynamicNodesOnceBeforeSplitting() {
        var resolutions = 0
        val node = Fragment(
            children = listOf(
                Dynamic(Unit) {
                    resolutions++
                    Fragment(kind = "dynamic", children = listOf(Literal("a,b,c")))
                },
            ),
        )

        val parts = node.split(",")

        assertEquals(1, resolutions)
        assertEquals(listOf("a", "b", "c"), parts.map { it.asString() })
        assertEquals(
            listOf("a", "b", "c").map {
                Fragment(children = listOf(Fragment(kind = "dynamic", children = listOf(Literal(it)))))
            },
            parts,
        )
    }
}
