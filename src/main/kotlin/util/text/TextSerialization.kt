package org.lain.engine.util.text

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.TextComponent
import net.kyori.adventure.text.format.TextDecoration
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver
import net.kyori.adventure.text.minimessage.tag.standard.StandardTags
import org.lain.engine.util.Color
import net.kyori.adventure.text.event.ClickEvent as AdventureClickEvent
import net.kyori.adventure.text.event.HoverEvent as AdventureHoverEvent
import net.kyori.adventure.text.format.Style as AdventureStyle

private val MINI_MESSAGE = MiniMessage.builder()
    .tags(
        TagResolver.resolver(
            StandardTags.color(),
            StandardTags.decorations(),
            StandardTags.reset(),
            StandardTags.newline(),
            StandardTags.gradient(),
            StandardTags.rainbow(),
            StandardTags.transition(),
            StandardTags.clickEvent(),
            StandardTags.hoverEvent(),
            StandardTags.insertion(),
        )
    )
    .build()

// Суть в том, что мы сериализуем через MiniMessage текст в внутренний формат kyori adventure, и после этого в движковый
fun String.parseTextNode(): TextNode = MINI_MESSAGE.deserialize(this).toTextNode()

private fun Component.toTextNode(): TextNode {
    require(this is TextComponent) { "Неподдерживаемый компонент текста: ${javaClass.simpleName}" }

    val children = buildList {
        if (content().isNotEmpty()) add(Literal(content()))
        children().forEach { add(it.toTextNode()) }
    }
    val style = style().toTextStyle()
    if (style == TextStyle.EMPTY) {
        return when (children.size) {
            0 -> Literal("")
            1 -> children.single()
            else -> Fragment(children = children)
        }
    }
    return Fragment(style = style, children = children)
}

private fun AdventureStyle.toTextStyle() = TextStyle(
    color = color()?.let { Color(it.value(), false) },
    bold = decoration(TextDecoration.BOLD).toBooleanOrNull(),
    italic = decoration(TextDecoration.ITALIC).toBooleanOrNull(),
    underlined = decoration(TextDecoration.UNDERLINED).toBooleanOrNull(),
    strikethrough = decoration(TextDecoration.STRIKETHROUGH).toBooleanOrNull(),
    obfuscated = decoration(TextDecoration.OBFUSCATED).toBooleanOrNull(),
    clickEvent = clickEvent()?.toClickEvent(),
    hoverEvent = hoverEvent()?.toHoverEvent(),
    insertion = insertion(),
)

private fun TextDecoration.State.toBooleanOrNull(): Boolean? = when (this) {
    TextDecoration.State.TRUE -> true
    TextDecoration.State.FALSE -> false
    TextDecoration.State.NOT_SET -> null
}

private fun AdventureClickEvent.toClickEvent(): ClickEvent = when (action()) {
    AdventureClickEvent.Action.OPEN_URL -> ClickEvent.OpenUrl(value())
    AdventureClickEvent.Action.RUN_COMMAND -> ClickEvent.RunCommand(value())
    AdventureClickEvent.Action.SUGGEST_COMMAND -> ClickEvent.SuggestCommand(value())
    AdventureClickEvent.Action.COPY_TO_CLIPBOARD -> ClickEvent.Copy(value())
    else -> throw IllegalArgumentException("Действие клика ${action()} не поддерживается TextNode")
}

private fun AdventureHoverEvent<*>.toHoverEvent(): HoverEvent {
    require(action() == AdventureHoverEvent.Action.SHOW_TEXT) {
        "Действие наведения ${action()} не поддерживается TextNode"
    }
    return HoverEvent.ShowText((value() as Component).toTextNode().asString())
}
