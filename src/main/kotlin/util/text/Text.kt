package org.lain.engine.util.text

import com.sun.org.apache.xml.internal.serialize.TextSerializer
import kotlinx.serialization.Contextual
import kotlinx.serialization.Serializable
import org.lain.engine.mc.Text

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

fun TextNode.walk(consumer: (TextNode) -> Boolean): Boolean {
    val resolved = resolved()
    if (!consumer(resolved)) return false
    if (resolved is Fragment) {
        for (child in resolved.children) {
            if (!child.walk(consumer)) return false
        }
    }

    return true
}

fun TextNode.visitText(
    consumer: (text: String) -> Boolean
): Boolean {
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

fun TextNode.asString(): String {
    val builder = StringBuilder()
    visitText {
        builder.append(it)
        true
    }
    return builder.toString()
}
