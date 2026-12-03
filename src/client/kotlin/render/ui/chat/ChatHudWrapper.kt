package org.lain.engine.client.render.ui.chat

import net.minecraft.client.GuiMessageTag
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MessageSignature
import net.minecraft.world.entity.player.ChatVisiblity
import org.lain.engine.client.chat.SystemMessage
import org.lain.engine.client.chat.VanillaText
import org.lain.engine.client.mc.ClientMixin
import org.lain.engine.client.mc.MinecraftClient

class ChatHudWrapper {
    private val chat get() = ClientMixin.getEngineClient().gameSession?.chat

    fun render(guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, focused: Boolean) {
        val dt = MinecraftClient.timer.realtimeDeltaTicks

        if (!isChatHidden()) {
            chat?.hud?.render(
                guiGraphics,
                mouseX.toFloat(),
                mouseY.toFloat(),
                dt,
            )
        }
    }

    fun storeVanillaMessage(component: Component, signature: MessageSignature?, tag: GuiMessageTag?) {
        val chatManager = chat ?: return
        val content = VanillaText(component)
        val engineMessage = SystemMessage(content)
        chatManager.addMessage(engineMessage)
    }

    private fun isChatHidden() = MinecraftClient.options.chatVisibility().get() == ChatVisiblity.HIDDEN
}
