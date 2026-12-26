package org.lain.engine.test.util.text

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.lain.engine.util.Color
import org.lain.engine.util.text.ClickEvent
import org.lain.engine.util.text.EditableSpannedText
import org.lain.engine.util.text.HoverEvent
import org.lain.engine.util.text.SpannedText
import org.lain.engine.util.text.TextSpan

class SpannedTextSerializationTest {
    @Serializable
    private data class Message(val text: SpannedText)

    @Test
    fun roundTripPreservesAllSpanTypesAndUtf16Ranges() {
        val source = EditableSpannedText("Привет 🌍")
        val spans = listOf(
            TextSpan.Bold(), TextSpan.Italic(), TextSpan.Underlined(),
            TextSpan.Strikethrough(), TextSpan.Obfuscated(),
            TextSpan.Colored(Color.RED), TextSpan.Clickable(ClickEvent.Copy("copy")),
            TextSpan.Hoverable(HoverEvent.ShowText("hint")),
            TextSpan.Insertion("insert"), TextSpan.Shake(0.5f),
        )
        spans.forEach { source.setSpan(it, 1, source.length) }

        val json = Json { classDiscriminator = "_type" }
        val restored = json.decodeFromString<Message>(json.encodeToString(Message(source))).text

        assertEquals(source.subSequence(0, source.length).toString(), restored.subSequence(0, restored.length).toString())
        assertEquals(spans.map { it::class }.toSet(), restored.getSpans().map { it::class }.toSet())
        restored.getSpans().forEach {
            assertEquals(1, restored.getSpanStart(it))
            assertEquals(source.length, restored.getSpanEnd(it))
        }
        val originalValues = spans.drop(5).toSet()
        assertEquals(originalValues, restored.getSpans().filter { it in originalValues }.toSet())
    }

    @Test
    fun equalSpansRemainSeparateAndCollapsedRangesSurvive() {
        val source = EditableSpannedText("abc")
        source.setSpan(TextSpan.Insertion("same"), 0, 0)
        source.setSpan(TextSpan.Insertion("same"), 3, 3)

        val restored = Json.decodeFromString<SpannedText>(Json.encodeToString<SpannedText>(source))
        val spans = restored.getSpans().toList()

        assertEquals(2, spans.size)
        assertEquals(spans[0], spans[1])
        assertNotSame(spans[0], spans[1])
        assertEquals(setOf(0 to 0, 3 to 3), spans.map {
            restored.getSpanStart(it) to restored.getSpanEnd(it)
        }.toSet())
    }

    @Test
    fun emptyTextPreservesCollapsedSpan() {
        val source = EditableSpannedText("")
        source.setSpan(TextSpan.Bold(), 0, 0)
        val restored = Json.decodeFromString<SpannedText>(Json.encodeToString<SpannedText>(source))
        assertEquals(0, restored.length)
        assertEquals(0, restored.getSpanStart(restored.getSpans().single()))
        assertEquals(0, restored.getSpanEnd(restored.getSpans().single()))
    }

    @Test
    fun rejectsInvalidRanges() {
        val source = EditableSpannedText("abc")
        source.setSpan(TextSpan.Bold(), 0, 3)
        val encoded = Json.parseToJsonElement(Json.encodeToString<SpannedText>(source)).jsonObject
        val span = encoded.getValue("spans").jsonArray.single().jsonObject.getValue("span")
        for ((start, end) in listOf(-1 to 2, 2 to 1, 0 to 4)) {
            val invalid = """{"text":"abc","spans":[{"span":$span,"start":$start,"end":$end}]}"""
            assertThrows<SerializationException> { Json.decodeFromString<SpannedText>(invalid) }
        }
    }
}
