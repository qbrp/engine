package org.lain.engine.util.text

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

object SpannedTextSerializer : KSerializer<SpannedText> {
    @Serializable
    private data class Content(val text: String, val spans: List<Range>)

    @Serializable
    private data class Range(val span: TextSpan, val start: Int, val end: Int)

    override val descriptor = Content.serializer().descriptor

    override fun serialize(encoder: Encoder, value: SpannedText) {
        val text = buildString(value.length) {
            for (index in 0 until value.length) append(value[index])
        }
        val ranges = value.getSpans().map { span ->
            Range(span, value.getSpanStart(span), value.getSpanEnd(span))
        }
        ranges.forEach { validateRange(it, text.length) }
        encoder.encodeSerializableValue(Content.serializer(), Content(text, ranges))
    }

    override fun deserialize(decoder: Decoder): SpannedText {
        val content = decoder.decodeSerializableValue(Content.serializer())
        content.spans.forEach { validateRange(it, content.text.length) }
        return EditableSpannedText(content.text).apply {
            content.spans.forEach { setSpan(it.span, it.start, it.end) }
        }
    }

    private fun validateRange(range: Range, length: Int) {
        if (range.start < 0 || range.end < range.start || range.end > length) {
            throw SerializationException("Invalid span range [${range.start}, ${range.end}) for text length $length")
        }
    }
}
