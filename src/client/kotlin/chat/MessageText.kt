package org.lain.engine.client.chat

import net.minecraft.client.gui.Font
import net.minecraft.client.gui.components.ComponentRenderUtils
import net.minecraft.network.chat.Component
import net.minecraft.util.FormattedCharSequence
import org.lain.engine.client.mc.MinecraftClient
import org.lain.engine.client.mc.parseMiniMessageClient
import org.lain.engine.mc.minecraft
import org.lain.engine.util.text.TextNode

sealed interface MessageText {
    fun lines(width: Int): List<FormattedCharSequence>
    fun sequence(): FormattedCharSequence
    fun contentString(): String

    companion object {
        val FONT: Font = MinecraftClient.font
    }
}

class EngineMessageText(
    val node: TextNode,
    val wrapped: VanillaText = VanillaText(node.minecraft())
) : MessageText by wrapped

class VanillaText(val component: Component) : MessageText {
    override fun lines(width: Int): List<FormattedCharSequence> =
        ComponentRenderUtils.wrapComponents(component, width, MessageText.FONT)

    override fun contentString(): String = component.string

    override fun sequence(): FormattedCharSequence {
        return component.visualOrderText
    }
}