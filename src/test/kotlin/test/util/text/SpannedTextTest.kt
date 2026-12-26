package org.lain.engine.test.util.text

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.lain.engine.util.text.EditableSpannedText
import org.lain.engine.util.text.ImmutableSpannedText
import org.lain.engine.util.text.TextSpan

class SpannedTextTest {
    @Test
    fun immutableSnapshotKeepsIndependentTextAndRanges() {
        val source = EditableSpannedText("abcdef")
        val span = TextSpan.Insertion("same")
        val equalSpan = TextSpan.Insertion("same")
        val collapsed = TextSpan.Bold()
        source.setSpan(span, 1, 3)
        source.setSpan(equalSpan, 3, 5)
        source.setSpan(collapsed, 6, 6)

        val snapshot = source.immutable()
        source.insert(0, "XY")
        source.removeSpan(equalSpan)
        source.setSpan(collapsed, 0, 0)

        assertEquals("abcdef", snapshot.toString())
        assertEquals(6, snapshot.length)
        assertEquals('b', snapshot[1])
        assertEquals("bcd", snapshot.subSequence(1, 4).toString())
        assertEquals(3, snapshot.getSpans().size)
        assertEquals(1, snapshot.getSpanStart(span))
        assertEquals(3, snapshot.getSpanEnd(span))
        assertEquals(3, snapshot.getSpanStart(equalSpan))
        assertEquals(5, snapshot.getSpanEnd(equalSpan))
        assertEquals(6, snapshot.getSpanStart(collapsed))
        assertEquals(6, snapshot.getSpanEnd(collapsed))
        assertSame(span, snapshot.getSpans(1, 2, TextSpan.Insertion::class).single())
        assertEquals("XYabcdef", source.toString())
    }

    @Test
    fun immutableTextCopiesMutableCharacterSequence() {
        val buffer = StringBuilder("abc")
        val snapshot = ImmutableSpannedText(buffer)
        buffer.append("def")
        assertEquals("abc", snapshot.toString())
        assertEquals(3, snapshot.length)
        assertTrue(snapshot.getSpans().isEmpty())
    }

    @Test
    fun writeTextExtendsSpans() {
        val partA = "Выделено "
        val partB = "[жирным]"

        val text = EditableSpannedText()

        text.insert(0, partA)
        text.insert(partA.length, partB)

        val span = TextSpan.Bold()
        text.setSpan(span, partA.length, text.length)

        val lengthBefore = text.length

        val append = "дополнительно "
        text.insert(partA.length + 1, append)

        assertEquals(lengthBefore + append.length, text.getSpanEnd(span))
    }

    @Test
    fun exposesCharactersLengthAndSubsequences() {
        val text = EditableSpannedText("Привет 🌍")

        assertEquals("Привет 🌍".length, text.length)
        assertEquals('П', text[0])
        assertEquals("ривет", text.subSequence(1, 6).toString())
        assertEquals("", text.subSequence(text.length, text.length).toString())
    }

    @Test
    fun insertWorksAtBeginningMiddleAndEnd() {
        val text = EditableSpannedText()
        text.insert(0, "ac")
        text.insert(1, "b")
        text.insert(0, "[")
        text.insert(text.length, "]")

        assertContent("[abc]", text)
    }

    @Test
    fun settingTheSameSpanAgainMovesItsRangeWithoutDuplicatingIt() {
        val text = EditableSpannedText("abcdef")
        val span = TextSpan.Bold()
        text.setSpan(span, 0, 2)
        text.setSpan(span, 3, 6)

        assertRange(text, span, 3, 6)
        assertEquals(listOf(span), text.getSpans(0, text.length, TextSpan.Bold::class))
        assertTrue(text.getSpans(0, 2, TextSpan.Bold::class).isEmpty())
    }

    @Test
    fun equalSpanValuesAreTrackedByIdentity() {
        val text = EditableSpannedText("abcdef")
        val first = TextSpan.Insertion("same")
        val second = TextSpan.Insertion("same")
        assertEquals(first, second)
        text.setSpan(first, 0, 2)
        text.setSpan(second, 3, 6)

        assertRange(text, first, 0, 2)
        assertRange(text, second, 3, 6)
        assertSame(first, text.getSpans(0, 2, TextSpan.Insertion::class).single())
        assertSame(second, text.getSpans(3, 6, TextSpan.Insertion::class).single())

        text.removeSpan(first)
        assertEquals(listOf(second), text.getSpans(0, 6, TextSpan.Insertion::class))
        assertRange(text, second, 3, 6)
        assertThrows<IllegalStateException> { text.getSpanStart(first) }
        assertThrows<IllegalStateException> { text.getSpanEnd(first) }
    }

    @Test
    fun queryingSpansFiltersByTypeAndRequiresAnOverlap() {
        val text = EditableSpannedText("abcdef")
        val bold = TextSpan.Bold()
        val italic = TextSpan.Italic()
        text.setSpan(bold, 1, 3)
        text.setSpan(italic, 2, 5)

        assertEquals(setOf(bold, italic), text.getSpans(2, 3, TextSpan::class).toSet())
        assertEquals(listOf(bold), text.getSpans(2, 3, TextSpan.Bold::class))
        assertTrue(text.getSpans(0, 1, TextSpan::class).isEmpty())
        assertEquals(listOf(italic), text.getSpans(3, 4, TextSpan::class))
        assertTrue(text.getSpans(5, 6, TextSpan::class).isEmpty())
    }

    @Test
    fun invalidSpanRangesDoNotReplaceAnExistingRange() {
        val text = EditableSpannedText("abc")
        val span = TextSpan.Bold()
        text.setSpan(span, 0, 3)

        for ((start, end) in listOf(-1 to 2, 2 to 1, 0 to 4)) {
            assertThrows<IllegalArgumentException> { text.setSpan(span, start, end) }
            assertRange(text, span, 0, 3)
        }
    }

    @Test
    fun zeroLengthSpanCanBeSetAndRemovedAtTheEndOfText() {
        val text = EditableSpannedText("abc")
        val span = TextSpan.Bold()
        text.setSpan(span, text.length, text.length)
        assertRange(text, span, 3, 3)

        text.removeSpan(span)
        text.removeSpan(span)
        assertThrows<IllegalStateException> { text.getSpanStart(span) }
        assertThrows<IllegalStateException> { text.getSpanEnd(span) }
    }

    @Test
    fun insertingBeforeASpanShiftsBothEnds() {
        val text = EditableSpannedText("abcdef")
        val span = TextSpan.Bold()
        text.setSpan(span, 3, 5)

        text.insert(1, "XY")

        assertContent("aXYbcdef", text)
        assertRange(text, span, 5, 7)
    }

    @Test
    fun insertingAfterASpanPreservesItsRange() {
        val text = EditableSpannedText("abcdef")
        val span = TextSpan.Bold()
        text.setSpan(span, 1, 3)

        text.insert(5, "XY")

        assertContent("abcdeXYf", text)
        assertRange(text, span, 1, 3)
    }

    @Test
    fun insertionAtInclusiveSpanBoundariesExtendsTheSpan() {
        for (index in listOf(2, 4)) {
            val text = EditableSpannedText("abcdef")
            val span = TextSpan.Bold()
            text.setSpan(span, 2, 4)

            text.insert(index, "XY")

            assertRange(text, span, 2, 6)
        }
    }

    @Test
    fun deletingBeforeASpanShiftsBothEnds() {
        val text = EditableSpannedText("abcdef")
        val span = TextSpan.Bold()
        text.setSpan(span, 4, 6)

        text.delete(1, 3)

        assertContent("adef", text)
        assertRange(text, span, 2, 4)
    }

    @Test
    fun deletingInsideASpanShrinksItByTheDeletedLength() {
        val text = EditableSpannedText("abcdef")
        val span = TextSpan.Bold()
        text.setSpan(span, 1, 6)

        text.delete(2, 4)

        assertContent("abef", text)
        assertRange(text, span, 1, 4)
    }

    @Test
    fun deletingAfterASpanPreservesItsRange() {
        val text = EditableSpannedText("abcdef")
        val span = TextSpan.Bold()
        text.setSpan(span, 0, 2)

        text.delete(3, 6)

        assertContent("abc", text)
        assertRange(text, span, 0, 2)
    }

    @Test
    fun replacingBeforeASpanShiftsItByTheLengthDifference() {
        val text = EditableSpannedText("abcdef")
        val span = TextSpan.Bold()
        text.setSpan(span, 4, 6)

        text.replace(1, 3, "XYZ")

        assertContent("aXYZdef", text)
        assertRange(text, span, 5, 7)
    }

    @Test
    fun replacingInsideASpanAdjustsItsEnd() {
        val text = EditableSpannedText("abcdef")
        val span = TextSpan.Bold()
        text.setSpan(span, 1, 6)

        text.replace(2, 4, "X")

        assertContent("abXef", text)
        assertRange(text, span, 1, 5)
    }

    @Test
    fun replacingAcrossSpanBoundariesStylesTheWholeReplacement() {
        val text = EditableSpannedText("abcdef")
        val left = TextSpan.Bold()
        val right = TextSpan.Italic()
        val covered = TextSpan.Underlined()
        text.setSpan(left, 0, 2)
        text.setSpan(right, 4, 6)
        text.setSpan(covered, 2, 4)

        text.replace(1, 5, "XYZ")

        assertContent("aXYZf", text)
        assertRange(text, left, 0, 4)
        assertRange(text, right, 1, 5)
        assertRange(text, covered, 1, 4)
    }

    @Test
    fun replacingAfterASpanPreservesItsRange() {
        val text = EditableSpannedText("abcdef")
        val span = TextSpan.Bold()
        text.setSpan(span, 0, 2)

        text.replace(3, 5, "XYZ")

        assertContent("abcXYZf", text)
        assertRange(text, span, 0, 2)
    }

    @Test
    fun replacingAnEmptyRangeUsesInclusiveInsertionBoundaries() {
        for (index in 2..4) {
            val text = EditableSpannedText("abcdef")
            val span = TextSpan.Bold()
            text.setSpan(span, 2, 4)

            text.replace(index, index, "XY")

            assertContent("abcdef".substring(0, index) + "XY" + "abcdef".substring(index), text)
            assertRange(text, span, 2, 6)
        }
    }

    @Test
    fun replacingWithAnEndBeyondTextUsesTheActualRemovedLength() {
        val text = EditableSpannedText("abcdef")
        val span = TextSpan.Bold()
        text.setSpan(span, 2, 6)

        text.replace(3, 100, "X")

        assertContent("abcX", text)
        assertRange(text, span, 2, 4)
    }

    @Test
    fun replacingWithEmptyTextKeepsCoveredSpansCollapsed() {
        val text = EditableSpannedText("abcdef")
        val span = TextSpan.Bold()
        text.setSpan(span, 2, 4)

        text.replace(1, 5, "")

        assertContent("af", text)
        assertRange(text, span, 1, 1)
    }

    @Test
    fun invalidReplacementRangesPreserveTextAndSpans() {
        val text = EditableSpannedText("abcdef")
        val span = TextSpan.Bold()
        text.setSpan(span, 1, 5)

        for ((start, end) in listOf(-1 to 2, 3 to 2, 7 to 8)) {
            assertThrows<IndexOutOfBoundsException> { text.replace(start, end, "X") }
            assertContent("abcdef", text)
            assertRange(text, span, 1, 5)
        }
    }

    @Test
    fun emptyEditsPreserveTextAndSpans() {
        val text = EditableSpannedText("abcdef")
        val span = TextSpan.Bold()
        text.setSpan(span, 1, 5)

        text.insert(3, "")
        text.delete(3, 3)
        text.replace(3, 3, "")

        assertContent("abcdef", text)
        assertRange(text, span, 1, 5)
    }

    @Test
    fun appendOverloadsAddToTheEndAndReturnTheSameEditable() {
        val text = EditableSpannedText("prefix")

        assertSame(text, text.append("AB"))
        assertSame(text, text.append('!'))
        assertSame(text, text.append("012345", 2, 4))

        assertContent("prefixAB!23", text)
    }

    private fun assertContent(expected: String, text: EditableSpannedText) {
        assertEquals(expected.length, text.length)
        assertEquals(expected, text.subSequence(0, text.length).toString())
    }

    private fun assertRange(text: EditableSpannedText, span: TextSpan, start: Int, end: Int) {
        assertEquals(start, text.getSpanStart(span), "Начало спана")
        assertEquals(end, text.getSpanEnd(span), "Конец спана")
    }
}
