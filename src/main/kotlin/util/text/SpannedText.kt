package org.lain.engine.util.text

import kotlinx.serialization.Serializable
import org.lain.engine.util.Color
import java.util.IdentityHashMap
import kotlin.reflect.KClass

@Serializable
sealed interface TextSpan {
    @Serializable class Bold : TextSpan
    @Serializable class Italic : TextSpan
    @Serializable class Underlined : TextSpan
    @Serializable class Strikethrough : TextSpan
    @Serializable class Obfuscated : TextSpan
    @Serializable data class Colored(val value: Color) : TextSpan
    @Serializable data class Clickable(val value: ClickEvent) : TextSpan
    @Serializable data class Hoverable(val value: HoverEvent) : TextSpan
    @Serializable data class Insertion(val value: String) : TextSpan
    @Serializable data class Shake(val factor: Float) : TextSpan
}

@Serializable(with = SpannedTextSerializer::class)
interface SpannedText : CharSequence {
    val spans: Collection<TextSpan>
    fun <T : TextSpan> getSpans(start: Int, end: Int, type: KClass<T>): List<T>
    fun getSpanStart(span: TextSpan): Int
    fun getSpanEnd(span: TextSpan): Int
    fun immutable(): SpannedText
    fun mutable(): SpannableText
}

interface SpannableText : SpannedText {
    fun setSpan(span: TextSpan, start: Int, end: Int)
    fun removeSpan(span: TextSpan)
}

interface EditableText : SpannableText, Appendable {
    fun insert(index: Int, text: CharSequence)
    fun delete(start: Int, end: Int)
    fun replace(start: Int, end: Int, text: String)
}

sealed class AbstractSpannedText(
    text: CharSequence,
) : SpannedText {
    protected val _spans = IdentityHashMap<TextSpan, SpanRange>()

    override val length: Int
        get() = text.length

    override val spans: Collection<TextSpan>
        get() = _spans.keys

    init {
        if (text is SpannedText) {
            text.spans.forEach { span ->
                _spans[span] = SpanRange(span, text.getSpanStart(span), text.getSpanEnd(span))
            }
        }
    }

    open val text: CharSequence = text

    override fun get(index: Int): Char = text[index]
    override fun subSequence(startIndex: Int, endIndex: Int): CharSequence = text.subSequence(startIndex, endIndex)

    override fun toString(): String = text.toString()

    private fun getSpans(start: Int, end: Int) =
        _spans.values.filter { range -> range.start < end && range.end > start }

    override fun <T : TextSpan> getSpans(
        start: Int,
        end: Int,
        type: KClass<T>
    ): List<T> {
        return getSpans(start, end)
            .filter { range -> type.isInstance(range.span) }
            .map { it.span as T }
    }

    override fun getSpanStart(span: TextSpan): Int {
        return _spans[span]?.start ?: error("Span $span is not associated with $this")
    }

    override fun getSpanEnd(span: TextSpan): Int {
        return _spans[span]?.end ?: error("Span $span is not associated with $this")
    }

    override fun immutable() = ImmutableSpannedText(this)

    override fun mutable() = EditableSpannedText(this)

    protected data class SpanRange(
        val span: TextSpan,
        var start: Int,
        var end: Int
    )
}

class ImmutableSpannedText(text: CharSequence) : AbstractSpannedText(text.toString())

class EditableSpannedText(text: CharSequence = "") : AbstractSpannedText(text), EditableText {
    override val text: StringBuilder = StringBuilder(text)

    private fun assertRange(start: Int, end: Int) {
        require(start >= 0 && start <= end && end <= text.length) {
            "Invalid span range, start $start must be >= 0, end $end must be <= start $start, end $end must be <= ${text.length}"
        }
    }

    override fun setSpan(span: TextSpan, start: Int, end: Int) {
        assertRange(start, end)
        _spans[span] = SpanRange(span, start, end)
    }

    override fun removeSpan(span: TextSpan) {
        _spans.remove(span)
    }

    override fun insert(index: Int, text: CharSequence) {
        val textLength = text.length
        this.text.insert(index, text)

        // inclusive границы
        _spans.values.forEach { range ->
            if (index < range.start) {
                range.start += textLength
            }
            if (index <= range.end) {
                range.end += textLength
            }
        }
    }

    override fun delete(start: Int, end: Int) {
        this.text.delete(start, end)

        _spans.values.forEach { range ->
            if (start >= range.start && end <= range.end) { // полностью внутри
                range.end -= end - start
            } else if (start >= range.start && start <= range.end) { // левая часть внутри
                range.end = start
            } else if (end <= range.end && end >= range.start) { // правая часть внутри
                range.start = end
            } else if (end < range.start) { // снаружи
                val len = end - start
                range.end -= len
                range.start -= len
            }
        }
    }

    override fun replace(start: Int, end: Int, text: String) {
        val end = end.coerceAtMost(this.text.length)
        this.text.replace(start, end, text)
        val delta = text.length - (end - start)

        _spans.values.forEach { range ->
            if (start >= range.start && end <= range.end) { // полностью внутри
                range.end += delta
            } else if (start >= range.start && start <= range.end) { // пересекает конец спана
                range.end = start + text.length
            } else if (end <= range.end && end >= range.start) { // пересекает начало спана
                range.start = start
                range.end += delta
            } else if (end < range.start) { // перед спаном
                range.start += delta
                range.end += delta
            } else if (start < range.start && end > range.end) { // полностью покрывает спан
                range.start = start
                range.end = start + text.length
            }
        }
    }

    override fun append(csq: CharSequence): java.lang.Appendable {
        insert(length, csq)
        return this
    }

    override fun append(csq: CharSequence, start: Int, end: Int): java.lang.Appendable? {
        insert(length, csq.subSequence(start, end))
        return this
    }

    override fun append(c: Char): java.lang.Appendable {
        insert(length, c.toString()) //TODO: оптимзировать?
        return this
    }
}