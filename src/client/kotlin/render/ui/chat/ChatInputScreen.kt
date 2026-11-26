package org.lain.engine.client.render.ui.chat

import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.CommandSuggestions
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.components.events.GuiEventListener
import net.minecraft.client.gui.narration.NarratedElementType
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent
import net.minecraft.network.chat.Style
import net.minecraft.util.StringUtil
import org.apache.commons.lang3.StringUtils
import org.lain.engine.client.chat.ChatHistoryEntry
import org.lain.engine.client.chat.ClientChat
import org.lain.engine.client.chat.ClientMessage
import org.lain.engine.client.mc.MinecraftClient

open class ChatInputScreen(val chat: ClientChat, private var initialText: String) : Screen(Component.translatable("chat_screen.title")) {
    lateinit var input: EditBox
    lateinit var commandSuggestions: CommandSuggestions
    var selectedMessage: ClientMessage? = null

    override fun init() {
        val minecraft = MinecraftClient
        addWidget(
            HandStatusButtonWidget(
                chat.client,
                width - 34,
                height - 48,
                32,
                32,
                Component.literal("Выставить руку")
            )
        )

        input = addWidget(object : ShakingTextFieldWidget(
            minecraft.fontFilterFishy,
            4,
            height - 12,
            width - 4,
            12,
            Component.translatable("chat.editBox")
        ) {
            override fun createNarrationMessage(): MutableComponent =
                super.createNarrationMessage().append(commandSuggestions.narrationMessage)
        }.apply {
            setMaxLength(256)
            setBordered(false)
            value = initialText
            setResponder(::onEdited)
            setCanLoseFocus(false)
        })

        commandSuggestions =
            CommandSuggestions(minecraft, this, input, font, false, false, 1, 10, true, -805306368)
        commandSuggestions.setAllowHiding(false)
        commandSuggestions.updateCommandInfo()

        addRenderableWidget(ChatBarWidget(chat.chatBar).also { bar ->
            bar.setPosition(2, height - 16 - bar.height)
        })
    }

    override fun setInitialFocus() = setInitialFocus(input)

    override fun setFocused(listener: GuiEventListener?) {
        // Получатель клавиатуры определяется фокусом экрана, а не флагом внутри EditBox.
        super.setFocused(if (::input.isInitialized) input else listener)
    }

    override fun resize(minecraft: Minecraft, width: Int, height: Int) {
        val text = input.value
        init(minecraft, width, height)
        input.value = text
        commandSuggestions.updateCommandInfo()
    }

    override fun removed() {
        chat.hud.resetScroll()
        chat.history.append()
        chat.endTyping()
    }

    private fun onEdited(text: String) {
        commandSuggestions.setAllowSuggestions(text != initialText)
        commandSuggestions.updateCommandInfo()
        chat.onTextInput(text)
    }

    override fun keyPressed(keyCode: Int, scanCode: Int, modifiers: Int): Boolean {
        if (commandSuggestions.keyPressed(keyCode, scanCode, modifiers)) return true
        if (super.keyPressed(keyCode, scanCode, modifiers)) return true

        when (keyCode) {
            InputConstants.KEY_ESCAPE -> MinecraftClient.setScreen(null)
            InputConstants.KEY_RETURN, InputConstants.KEY_NUMPADENTER -> {
                handleChatInput(input.value)
            }
            InputConstants.KEY_DELETE -> selectedMessage?.let { chat.hud.removeMessage(it.id) }
            InputConstants.KEY_C -> selectedMessage?.takeIf { modifiers and InputConstants.MOD_CONTROL != 0 }?.let {
                MinecraftClient.keyboardHandler.clipboard = it.text.contentString()
            }
            InputConstants.KEY_UP -> moveInHistory(-1)
            InputConstants.KEY_DOWN -> moveInHistory(1)
            InputConstants.KEY_PAGEUP -> chat.hud.scroll(-70f)
            InputConstants.KEY_PAGEDOWN -> chat.hud.scroll(70f)
            else -> return false
        }
        return true
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, horizontalScroll: Double, verticalScroll: Double): Boolean {
        val scroll = verticalScroll.coerceIn(-1.0, 1.0)
        if (commandSuggestions.mouseScrolled(scroll)) return true

        val speed = if (hasShiftDown()) 1.0 else 7.0
        chat.hud.scroll((scroll * speed).toFloat())
        return true
    }

    override fun mouseClicked(mouseX: Double, mouseY: Double, button: Int): Boolean {
        if (commandSuggestions.mouseClicked(mouseX.toInt().toDouble(), mouseY.toInt().toDouble(), button)) {
            return true
        }
        if (super.mouseClicked(mouseX, mouseY, button)) {
            if (!input.isMouseOver(mouseX, mouseY)) setDragging(false)
            return true
        }
        if (button != InputConstants.MOUSE_BUTTON_LEFT) return false

        selectedMessage = chat.hud.messageAt(mouseX.toFloat(), mouseY.toFloat())?.message
        val style = styleAt(mouseX, mouseY) ?: return false
        if (!handleComponentClicked(style)) return false

        initialText = input.value
        return true
    }

    override fun insertText(text: String, replace: Boolean) {
        if (replace) input.value = text else input.insertText(text)
    }

    fun moveInHistory(offset: Int) {
        val entry = chat.history.move(offset) ?: return
        input.value = entry.text
        chat.pipelines[entry.pipeline]?.let { chat.pipeline = it }
    }

    override fun render(graphics: GuiGraphics, mouseX: Int, mouseY: Int, delta: Float) {
        graphics.fill(
            2,
            height - 14,
            width - 2,
            height - 2,
            MinecraftClient.options.getBackgroundColor(Int.MIN_VALUE)
        )
        input.render(graphics, mouseX, mouseY, delta)
        super.render(graphics, mouseX, mouseY, delta)

        val pose = graphics.pose()
        pose.pushPose()
        pose.translate(0f, 0f, 200f)
        commandSuggestions.render(graphics, mouseX, mouseY)
        pose.popPose()

        val style = styleAt(mouseX.toDouble(), mouseY.toDouble())
        if (style?.hoverEvent != null) {
            graphics.renderComponentHoverEffect(font, style, mouseX, mouseY)
        }
    }

    override fun renderBackground(graphics: GuiGraphics, mouseX: Int, mouseY: Int, delta: Float) {}

    override fun isPauseScreen() = false

    override fun updateNarrationState(output: NarrationElementOutput) {
        output.add(NarratedElementType.TITLE, title)
        output.add(NarratedElementType.USAGE, USAGE_TEXT)

        val text = input.value
        if (text.isNotEmpty()) {
            output.nest().add(NarratedElementType.TITLE, Component.translatable("chat_screen.message", text))
        }
    }

    private fun styleAt(mouseX: Double, mouseY: Double): Style? =
        chat.hud.hit(mouseX.toFloat(), mouseY.toFloat())?.style

    fun handleChatInput(text: String) {
        val message = normalizeChatMessage(text)
        if (message.isEmpty()) return

        chat.history.entries += ChatHistoryEntry(chat.pipeline.id, message)
        if (message.startsWith('/')) {
            MinecraftClient.player?.connection?.sendCommand(message.substring(1))
        } else {
            chat.sendMessage(message)
        }

        input.value = ""
        if (chat.client.options.chatInputSendClosesChat) {
            MinecraftClient.setScreen(null)
        }
    }

    fun normalizeChatMessage(text: String): String =
        StringUtil.trimChatMessage(StringUtils.normalizeSpace(text.trim { it <= ' ' }))

    companion object {
        private val USAGE_TEXT: Component = Component.translatable("chat_screen.usage")
    }
}
