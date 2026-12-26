package org.lain.engine.mc

import net.kyori.adventure.platform.fabric.impl.NonWrappingComponentSerializer
import net.minecraft.locale.Language
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.ComponentContents
import net.minecraft.network.chat.FormattedText
import net.minecraft.network.chat.Style
import net.minecraft.network.chat.TextColor
import net.minecraft.network.chat.contents.PlainTextContents
import net.minecraft.util.FormattedCharSequence
import org.lain.engine.mixin.StyleAccessor
import org.lain.engine.util.Color
import org.lain.engine.util.text.*
import org.lain.engine.util.text.TextNode
import java.util.Optional
import net.minecraft.network.chat.ClickEvent as MinecraftClickEvent
import net.minecraft.network.chat.HoverEvent as MinecraftHoverEvent

private fun TextStyle.minecraft(): Style {
    if (this == TextStyle.EMPTY) return Style.EMPTY

    val minecraftClickEvent = clickEvent?.let { event ->
        val action = when (event) {
            is ClickEvent.OpenUrl -> MinecraftClickEvent.Action.OPEN_URL
            is ClickEvent.RunCommand -> MinecraftClickEvent.Action.RUN_COMMAND
            is ClickEvent.SuggestCommand -> MinecraftClickEvent.Action.SUGGEST_COMMAND
            is ClickEvent.Copy -> MinecraftClickEvent.Action.COPY_TO_CLIPBOARD
            else -> null
        }
        action?.let { MinecraftClickEvent(it, event.value) }
    }
    val minecraftHoverEvent = hoverEvent?.let { event ->
        when (event) {
            is HoverEvent.ShowText -> MinecraftHoverEvent(MinecraftHoverEvent.Action.SHOW_TEXT, Component.literal(event.value))
        }
    }

    return StyleAccessor.`engine$create`(
        color?.let { TextColor.fromRgb(it.rgb) },
        bold,
        italic,
        underlined,
        strikethrough,
        obfuscated,
        minecraftClickEvent,
        minecraftHoverEvent,
        insertion,
        null,
    )
}

class TextNodeWrapper(val node: TextNode) : Text {
    private val fragment get() = node as? Fragment
    private val literal get() = node as? Literal
    private val coercedStyle = fragment?.style?.minecraft() ?: Style.EMPTY
    private val contents = literal?.text?.let { PlainTextContents.create(it) } ?: PlainTextContents.EMPTY
    private val siblings = fragment?.children?.map { it.minecraft() } ?: emptyList()
    private val kyoriWrapped by lazy { NonWrappingComponentSerializer.INSTANCE.deserialize(this) }

    private var visualOrderText: FormattedCharSequence = FormattedCharSequence.EMPTY
    private var decomposedWith: Language? = null

    override fun getStyle(): Style = coercedStyle
    override fun getContents(): ComponentContents = contents
    override fun getSiblings(): List<Component> = siblings

    /** @see net.minecraft.network.chat.MutableComponent.getVisualOrderText */
    override fun getVisualOrderText(): FormattedCharSequence {
        val language = Language.getInstance()
        if (this.decomposedWith !== language) {
            this.visualOrderText = language.getVisualOrder(this)
            this.decomposedWith = language
        }
        return this.visualOrderText
    }

    override fun asComponent(): net.kyori.adventure.text.Component = kyoriWrapped
}

fun TextNode.minecraft() = TextNodeWrapper(this)

fun Component.toTextNode(): TextNode {
    if (this is TextNodeWrapper) return node

    // Обход раскрывает переводы и вычисляет наследуемые стили до преобразования в плоские фрагменты.
    val children = buildList<TextNode> {
        visit(FormattedText.StyledContentConsumer<Unit> { style, text ->
            if (text.isNotEmpty()) {
                val node = Literal(text)
                val textStyle = style.toTextStyle()
                add(if (textStyle == TextStyle.EMPTY) node else Fragment(textStyle, children = listOf(node)))
            }
            Optional.empty()
        }, Style.EMPTY)
    }
    return when (children.size) {
        0 -> Literal("")
        1 -> children.single()
        else -> Fragment(children = children)
    }
}

private fun Style.toTextStyle(): TextStyle {
    if (isEmpty) return TextStyle.EMPTY

    return TextStyle(
        color = color?.let { Color(it.value, false) },
        bold = isBold,
        italic = isItalic,
        underlined = isUnderlined,
        strikethrough = isStrikethrough,
        obfuscated = isObfuscated,
        clickEvent = clickEvent?.let { event ->
            when (event.action) {
                MinecraftClickEvent.Action.OPEN_URL -> ClickEvent.OpenUrl(event.value)
                MinecraftClickEvent.Action.RUN_COMMAND -> ClickEvent.RunCommand(event.value)
                MinecraftClickEvent.Action.SUGGEST_COMMAND -> ClickEvent.SuggestCommand(event.value)
                MinecraftClickEvent.Action.COPY_TO_CLIPBOARD -> ClickEvent.Copy(event.value)
                else -> null
            }
        },
        hoverEvent = hoverEvent?.getValue(MinecraftHoverEvent.Action.SHOW_TEXT)?.let {
            HoverEvent.ShowText(it.string)
        },
        insertion = insertion,
    )
}
