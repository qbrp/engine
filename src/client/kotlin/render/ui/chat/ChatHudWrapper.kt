package org.lain.engine.client.render.ui.chat

import net.minecraft.client.GuiMessageTag
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.ChatComponent
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MessageSignature
import net.minecraft.network.chat.Style
import net.minecraft.world.entity.player.ChatVisiblity
import org.lain.engine.chat.MessageId
import org.lain.engine.client.chat.ClientMessage
import org.lain.engine.client.chat.SYSTEM_CHANNEL
import org.lain.engine.client.chat.VanillaText
import org.lain.engine.client.mc.ClientMixin
import org.lain.engine.client.mc.chat.MinecraftChat.chatManager
import org.lain.engine.client.mixin.chat.ChatHudAccessor

class ChatHudWrapper(chatHud: ChatComponent) {
    private val access = chatHud as ChatHudAccessor
    private val minecraft get() = access.`engine$getMinecraft`()
    private val hud get() = chatManager?.hud

    fun render(guiGraphics: GuiGraphics, mouseX: Int, mouseY: Int, focused: Boolean) {
        val manager = chatManager
        val dt = minecraft.timer.realtimeDeltaTicks

        if (!isChatHidden()) {
            manager?.hud?.render(
                guiGraphics,
                mouseX.toFloat(),
                mouseY.toFloat(),
                dt,
                focused || ClientMixin.shouldFocusChatIfNot(),
            )
        }
    }

    fun getClickedComponentStyleAt(mouseX: Double, mouseY: Double): Style? {
        if (isChatHidden() || minecraft.options.hideGui) return null
        return hud?.hit(mouseX.toFloat(), mouseY.toFloat())?.style
    }

    fun selectMessage(mouseX: Double, mouseY: Double): Boolean {
        val clicked = hud?.messageAt(mouseX.toFloat(), mouseY.toFloat())?.message
        hud?.selectedMessage = clicked
        return clicked != null
    }

    fun scrollChat(amount: Int): Boolean {
        val hud = hud ?: return false
        hud.scroll(amount.toFloat())
        return true
    }

    fun resetScroll() {
        hud?.resetScroll()
    }

    fun storeVanillaMessage(component: Component, signature: MessageSignature?, tag: GuiMessageTag?) {
        val chatManager = chatManager ?: return
        val content = VanillaText(component)
        val engineMessage = ClientMessage(
            content,
            SYSTEM_CHANNEL,
            "Cистема",
            id = MessageId.next(),
        )
        chatManager.addMessage(engineMessage)
    }

    private fun isChatHidden() = minecraft.options.chatVisibility().get() == ChatVisiblity.HIDDEN
}
