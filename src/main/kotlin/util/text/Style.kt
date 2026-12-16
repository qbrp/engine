package org.lain.engine.util.text

import kotlinx.serialization.Serializable
import org.lain.engine.util.Color

@Serializable
data class TextStyle(
    val color: Color? = null,
    val bold: Boolean? = null,
    val italic: Boolean? = null,
    val underlined: Boolean? = null,
    val strikethrough: Boolean? = null,
    val obfuscated: Boolean? = null,
    val clickEvent: ClickEvent? = null,
    val hoverEvent: HoverEvent? = null,
    val insertion: String? = null,
) {
    fun applyTo(style: TextStyle): TextStyle {
        if (this === EMPTY) return style
        if (style === EMPTY) return this

        return TextStyle(
            color = color ?: style.color,
            bold = bold ?: style.bold,
            italic = italic ?: style.italic,
            underlined = underlined ?: style.underlined,
            strikethrough = strikethrough ?: style.strikethrough,
            obfuscated = obfuscated ?: style.obfuscated,
            clickEvent = clickEvent ?: style.clickEvent,
            hoverEvent = hoverEvent ?: style.hoverEvent,
            insertion = insertion ?: style.insertion,
        )
    }

    companion object {
        val EMPTY = TextStyle()
    }
}

@Serializable
sealed class ClickEvent(val type: String) {
    abstract val value: String
    @Serializable data class OpenUrl(override val value: String) : ClickEvent("open_url")
    @Serializable data class RunCommand(override val value: String) : ClickEvent("run_command")
    @Serializable data class SuggestCommand(override val value: String) : ClickEvent("suggest_command")
    @Serializable data class Copy(override val value: String) : ClickEvent("copy")
    data class Custom(override val value: String) : ClickEvent("custom")
}

@Serializable
sealed class HoverEvent(val type: String) {
    abstract val value: String
    @Serializable data class ShowText(override val value: String) : HoverEvent("show_text")
}
