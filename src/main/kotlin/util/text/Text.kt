package org.lain.engine.util.text

import kotlinx.serialization.Serializable

@Serializable
sealed interface TextNode

@Serializable
data class Literal(val text: String) : TextNode

@Serializable
data class Fragment(
    val style: TextStyle = TextStyle.EMPTY,
    val kind: String? = null,
    val children: List<TextNode> = emptyList(),
) : TextNode

data class Dynamic(
    val data: Any,
    val resolve: () -> TextNode
) : TextNode

fun TextNode.resolved(): TextNode = (this as? Dynamic)?.resolve() ?: this

fun TextNode.withStyle(style: TextStyle): TextNode = when (this) {
    is Fragment -> copy(style = style.applyTo(this.style))
    is Literal -> Fragment(children = listOf(this), style = style)
    is Dynamic -> resolve().withStyle(style)
}

fun TextNode.walk(sink: (TextNode) -> Boolean): Boolean {
    val resolved = resolved()
    if (!sink(resolved)) return false
    if (resolved is Fragment) {
        for (child in resolved.children) {
            if (!child.walk(sink)) return false
        }
    }

    return true
}

fun TextNode.visitText(consumer: (text: String) -> Boolean): Boolean {
    return when (this) {
        is Literal -> consumer(text)
        is Fragment -> {
            children.all { child -> child.visitText(consumer) }
        }

        is Dynamic -> resolve().visitText(consumer)
    }
}

fun TextNode.visitTextStyled(
    style: TextStyle = TextStyle.EMPTY,
    consumer: (text: String, style: TextStyle) -> Boolean
): Boolean {
    return when (this) {
        is Literal -> consumer(text, style)
        is Fragment -> {
            val resolvedStyle = this.style.applyTo(style)
            children.all { child ->
                child.visitTextStyled(resolvedStyle, consumer)
            }
        }

        is Dynamic -> resolve().visitTextStyled(style, consumer)
    }
}

fun TextNode.string(): String {
    val builder = StringBuilder()
    visitText {
        builder.append(it)
        true
    }
    return builder.toString()
}


fun TextNode.spanned(): EditableSpannedText {
    val builder = EditableSpannedText()
    val spans = mutableListOf<Triple<TextSpan, Int, Int>>()
    var i = 0
    visitTextStyled { text, style ->
        val len = text.length
        builder.append(text)

        fun setSpan(span: TextSpan) {
            spans += Triple(span, i, i + len)
        }

        if (style.color != null) {
            setSpan(TextSpan.Colored(style.color))
        }
        if (style.italic == true) setSpan(TextSpan.Italic())
        if (style.bold == true) setSpan(TextSpan.Bold())
        if (style.obfuscated == true) setSpan(TextSpan.Obfuscated())
        if (style.strikethrough == true) setSpan(TextSpan.Strikethrough())
        if (style.underlined == true) setSpan(TextSpan.Underlined())
        style.clickEvent?.let { setSpan(TextSpan.Clickable(it)) }
        style.hoverEvent?.let { setSpan(TextSpan.Hoverable(it)) }
        style.insertion?.let { setSpan(TextSpan.Insertion(it)) }

        i += len
        true
    }
    spans.forEach { (span, start, end) -> builder.setSpan(span, start, end) }
    return builder
}
