package org.lain.engine.util.text

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.awt.Color

@Serializable
data class TextStyle(
    @Serializable(with = AwtColorSerializer::class)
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

object AwtColorSerializer : KSerializer<Color> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("java.awt.Color", PrimitiveKind.INT)

    override fun serialize(encoder: Encoder, value: Color) {
        encoder.encodeInt(value.rgb)
    }

    override fun deserialize(decoder: Decoder): Color = Color(decoder.decodeInt(), true)
}

@Serializable
sealed class ClickEvent(val type: String) {
    abstract val value: String
    @Serializable data class OpenUrl(override val value: String) : ClickEvent("open_url")
    @Serializable data class RunCommand(override val value: String) : ClickEvent("run_command")
    @Serializable data class SuggestCommand(override val value: String) : ClickEvent("suggest_command")
    @Serializable data class Copy(override val value: String) : ClickEvent("copy")
}

@Serializable
sealed class HoverEvent(val type: String) {
    abstract val value: String
    @Serializable data class ShowText(override val value: String) : HoverEvent("show_text")
}
