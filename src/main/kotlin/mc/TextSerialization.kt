package org.lain.engine.mc

import com.google.gson.JsonParser
import com.mojang.serialization.JsonOps
import net.kyori.adventure.text.minimessage.MiniMessage
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.ComponentSerialization
import org.lain.engine.util.math.parseHexColor
import org.lain.engine.util.requireEngineMinecraftServer
import org.slf4j.LoggerFactory

fun String.escapeSlashes(): String {
    return replace("\\", "\\\\")
}

fun String.removeLegacyFormattingCodes(): String {
    return this.escapeSlashes()
        .replace("§", "&")
        .replace("&0", "<black>")
        .replace("&1", "<dark_blue>")
        .replace("&2", "<dark_green>")
        .replace("&3", "<dark_aqua>")
        .replace("&4", "<dark_red>")
        .replace("&5", "<dark_purple>")
        .replace("&6", "<gold>")
        .replace("&7", "<gray>")
        .replace("&8", "<dark_gray>")
        .replace("&9", "<blue>")
        .replace("&a", "<green>")
        .replace("&b", "<aqua>")
        .replace("&c", "<red>")
        .replace("&d", "<light_purple>")
        .replace("&e", "<yellow>")
        .replace("&f", "<white>")
        .replace("&r", "<reset>")
        .replace("&l", "<bold>")
        .replace("&o", "<italic>")
}

val TEXT_LOGGER = LoggerFactory.getLogger("Engine Text Serialization")

fun String.parseMiniMessage(): Component {
    val text = this.removeLegacyFormattingCodes()

    val component = MiniMessage.miniMessage().deserialize(text)
    val server = requireEngineMinecraftServer()
    return try {
        server.miniMessageAudiences.toNative(component)
    } catch (e: Throwable) {
        TEXT_LOGGER.error("Возникла ошибка при десериализации текста MiniMessage:\n$this", e)
        val jsonObject = JsonParser.parseString(GsonComponentSerializer.gson().serialize(component))
        ComponentSerialization.CODEC
            .parse(JsonOps.INSTANCE, jsonObject)
            .getOrThrow()
    }
}

fun String.parseMiniMessageLegacy(): Component {
    val jsonObject = JsonParser.parseString(GsonComponentSerializer.gson().serialize(MiniMessage.miniMessage().deserialize(this)))
    return ComponentSerialization.CODEC
        .parse(JsonOps.INSTANCE, jsonObject)
        .getOrThrow()
}