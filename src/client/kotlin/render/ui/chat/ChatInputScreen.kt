package org.lain.engine.client.render.ui.chat

import com.daqem.uilib.client.gui.AbstractScreen
import com.daqem.uilib.client.gui.component.io.MultiLineTextBoxComponent
import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.CommandSuggestions
import net.minecraft.client.gui.components.EditBox
import net.minecraft.client.gui.components.MultilineTextField
import net.minecraft.client.gui.components.events.GuiEventListener
import net.minecraft.client.gui.narration.NarratedElementType
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent
import net.minecraft.network.chat.Style
import net.minecraft.util.ColorRGBA
import net.minecraft.util.StringUtil
import org.apache.commons.lang3.StringUtils
import org.lain.engine.chat.ChatPipelineHotkey
import org.lain.engine.client.chat.ClientChat
import org.lain.engine.client.chat.ClientMessage
import org.lain.engine.client.mc.MinecraftClient
import org.lain.engine.client.render.ui.ColorMc
import org.lain.engine.util.Color

open class ChatInputScreen(val chat: ClientChat, private var initialText: String) :
    AbstractScreen(Component.translatable("chat_screen.title")) {
    lateinit var input: MultiLineTextBoxComponent
    lateinit var commandInput: EditBox
    lateinit var commandSuggestions: CommandSuggestions
    var selectedMessage: ClientMessage? = null

    private val messageInputState = MessageInputState()
    private val commandInputState = CommandInputState()
    private var inputState: InputState = messageInputState

    private var updatingInput = false
    private var acceptedInputText = ""
    private val inputText get() = inputState.text

    private val inputHeight by lazy { font.lineHeight * VISIBLE_INPUT_LINES + 8 }

    fun getBgPipelineColor(): Int {
        val base = Color(MinecraftClient.options.getBackgroundColor(Int.MIN_VALUE))
        return base.blend(chat.pipeline.color.rgb, 0.15f).integer
    }

    private abstract class InputState {
        abstract val text: String
        open val focusTarget: GuiEventListener? get() = null
        abstract fun setText(text: String): Boolean
        abstract fun enter()
        abstract fun exit()
        abstract fun isMouseOver(mouseX: Double, mouseY: Double): Boolean
        open fun updateSuggestions() {}
        open fun keyPressed(keyCode: Int, scanCode: Int, modifiers: Int) = false
        open fun mouseScrolled(amount: Double) = false
        open fun mouseClicked(mouseX: Double, mouseY: Double, button: Int) = false
        open fun render(graphics: GuiGraphics, mouseX: Int, mouseY: Int) {}
    }

    private inner class MessageInputState : InputState() {
        override val text get() = input.value

        override fun setText(text: String): Boolean {
            input.value = text
            return input.value == text
        }

        override fun enter() {
            input.isVisible = true
            input.isFocused = true
        }

        override fun exit() {
            input.isVisible = false
            input.isFocused = false
        }

        override fun isMouseOver(mouseX: Double, mouseY: Double) = input.isTotalHovered(mouseX, mouseY)

        override fun render(graphics: GuiGraphics, mouseX: Int, mouseY: Int) {
            val pipeline = chat.pipeline
            val text = pipeline.name
            val textWidth = font.width(text)
            graphics.drawString(
                font,
                text,
                width - textWidth,
                height - inputHeight - font.lineHeight,
                pipeline.color.rgb
            )
        }
    }

    private inner class CommandInputState : InputState() {
        override val text get() = commandInput.value
        override val focusTarget get() = commandInput

        override fun setText(text: String): Boolean {
            commandInput.value = text
            commandInput.moveCursorToEnd(false)
            return commandInput.value == text
        }

        override fun enter() {
            commandInput.visible = true
            commandInput.isFocused = true
        }

        override fun exit() {
            commandInput.visible = false
            commandInput.isFocused = false
        }

        override fun isMouseOver(mouseX: Double, mouseY: Double) = commandInput.isMouseOver(mouseX, mouseY)

        override fun updateSuggestions() {
            commandSuggestions.setAllowSuggestions(text != initialText)
            commandSuggestions.updateCommandInfo()
        }

        override fun keyPressed(keyCode: Int, scanCode: Int, modifiers: Int) =
            commandSuggestions.keyPressed(keyCode, scanCode, modifiers)

        override fun mouseScrolled(amount: Double) = commandSuggestions.mouseScrolled(amount)

        override fun mouseClicked(mouseX: Double, mouseY: Double, button: Int) =
            commandSuggestions.mouseClicked(mouseX, mouseY, button)

        override fun render(graphics: GuiGraphics, mouseX: Int, mouseY: Int) {
            graphics.fill(
                2, height - 14, width - 2, height - 2,
                MinecraftClient.options.getBackgroundColor(Int.MIN_VALUE)
            )
            val pose = graphics.pose()
            pose.pushPose()
            pose.translate(0f, 0f, 200f)
            commandSuggestions.render(graphics, mouseX, mouseY)
            pose.popPose()
        }
    }

    override fun init() {
        if (::input.isInitialized) removeComponent(input)
        updatingInput = true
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

        val screenWidth = width
        addComponent(
            object : MultiLineTextBoxComponent(4, height - inputHeight, width - 4, inputHeight) {
                private fun fitsInput(text: String): Boolean {
                    if (text.any { it == '\n' || it == '\r' || it == '\u0085' || it == '\u2028' || it == '\u2029' }) {
                        return false
                    }
                    if (text.startsWith('/')) return true
                    val measurement = MultilineTextField(minecraft.font, width - totalInnerPadding())
                    measurement.setValue(text)
                    return measurement.lineCount <= MAX_INPUT_LINES
                }

                override fun setValue(text: String) {
                    if (fitsInput(text)) super.setValue(text)
                }

                override fun setValueListener(listener: java.util.function.Consumer<String>) {
                    var acceptedText = value
                    var restoring = false
                    super.setValueListener { text ->
                        if (!restoring) {
                            if (fitsInput(text)) {
                                acceptedText = text
                                listener.accept(text)
                            } else {
                                // Восстановление не должно повторно уведомлять слушателя ввода.
                                restoring = true
                                try {
                                    super.setValue(acceptedText)
                                } finally {
                                    restoring = false
                                }
                            }
                        }
                    }
                }

                override fun renderBackground(graphics: GuiGraphics) {
                    graphics.fill(
                        -2, 0, screenWidth - 4, inputHeight,
                        getBgPipelineColor()
                    )
                    if (hasInputValidationErrors()) {
                        super.renderBackground(graphics)
                    }
                }

                override fun setFocused(focused: Boolean) {
                    super.setFocused(focused && inputState === messageInputState)
                }
            }
                .apply {
                    setCharacterLimit(512)
                    value = initialText
                    setValueListener { onEdited(it) }
                    isVisible = false
                    input = this
                }
        )

        commandInput = addRenderableWidget(object : EditBox(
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
            setMaxLength(512)
            isBordered = false
            value = initialText
            setResponder(::onEdited)
            visible = false
        })

        commandSuggestions =
            CommandSuggestions(minecraft, this, commandInput, font, false, false, 1, 10, true, -805306368)
        commandSuggestions.setAllowHiding(false)
        commandSuggestions.updateCommandInfo()

        addRenderableWidget(ChatBarWidget(chat.chatBar).also { bar ->
            bar.setPosition(2, height - inputHeight - 2 - bar.height)
        })
        super.init()
        updatingInput = false
        setInputText(initialText)
    }

    override fun setFocused(listener: GuiEventListener?) {
        super.setFocused(if (::commandInput.isInitialized) inputState.focusTarget ?: listener else listener)
    }

    override fun resize(minecraft: Minecraft, width: Int, height: Int) {
        val text = inputText
        initialText = text
        init(minecraft, width, height)
    }

    override fun removed() {
        chat.hud.resetScroll()
        chat.history.append()
        chat.endTyping()
    }

    private fun onEdited(text: String) {
        updateInput(text, replaceText = false)
    }

    private fun updateInput(text: String, replaceText: Boolean) {
        if (updatingInput) return
        updatingInput = true
        try {
            val nextState = if (text.startsWith('/')) commandInputState else messageInputState
            if ((replaceText || nextState !== inputState) && !nextState.setText(text)) {
                // При отказе в переходе восстанавливаем текст текущего состояния.
                inputState.setText(acceptedInputText)
                return
            }
            inputState.exit()
            inputState = nextState
            inputState.enter()
            focused = inputState.focusTarget
            acceptedInputText = inputText
        } finally {
            updatingInput = false
        }
        inputState.updateSuggestions()
        chat.onTextInput(inputText)
    }

    private fun setInputText(text: String) {
        updateInput(text, replaceText = true)
    }

    override fun keyPressed(keyCode: Int, scanCode: Int, modifiers: Int): Boolean {
        if (keyCode == InputConstants.KEY_RETURN || keyCode == InputConstants.KEY_NUMPADENTER) {
            handleChatInput(inputText)
            return true
        }

        val control = modifiers and InputConstants.MOD_CONTROL != 0
        val alt = modifiers and InputConstants.KEY_LALT != 0
        when (keyCode) {
            InputConstants.KEY_ESCAPE -> MinecraftClient.setScreen(null)
            InputConstants.KEY_DELETE -> selectedMessage?.let { chat.hud.removeMessage(it.id) }
            InputConstants.KEY_C -> selectedMessage?.takeIf { control }?.let {
                MinecraftClient.keyboardHandler.clipboard = it.text.contentString()
            }

            InputConstants.KEY_UP -> if (control) moveInHistory(-1)
            InputConstants.KEY_DOWN -> if (control) moveInHistory(1)
            InputConstants.KEY_PAGEUP -> chat.hud.scroll(chat.hud.resolveAreaHeight())
            InputConstants.KEY_PAGEDOWN -> chat.hud.scroll(-chat.hud.resolveAreaHeight())
            else -> chat.pipelines.values
                .firstOrNull {
                    val hotkey = it.hotkey ?: return@firstOrNull false
                    val modifierPressed = when (hotkey.modifier) {
                        ChatPipelineHotkey.Modifier.CTRL -> control
                        ChatPipelineHotkey.Modifier.ALT -> alt
                    }
                    hotkey.key == keyCode && modifierPressed
                }
                ?.let {
                    chat.pipeline = it
                    return true
                }
        }

        if (inputState.keyPressed(keyCode, scanCode, modifiers)) return true

        if (keyCode == InputConstants.KEY_TAB) {
            val currentTabRollIdx = chat.tabRoll.indexOf(chat.pipeline).takeIf { it != -1 } ?: (chat.lastTabRollIdx - 1)
            var tabRollIdx = currentTabRollIdx + 1
            if (tabRollIdx > chat.tabRoll.lastIndex) {
                tabRollIdx = 0
            }
            chat.pipeline = chat.tabRoll[tabRollIdx]
            chat.lastTabRollIdx = tabRollIdx
        }

        return super.keyPressed(keyCode, scanCode, modifiers)
    }

    override fun mouseScrolled(
        mouseX: Double,
        mouseY: Double,
        horizontalScroll: Double,
        verticalScroll: Double
    ): Boolean {
        val scroll = verticalScroll.coerceIn(-1.0, 1.0)
        if (inputState.mouseScrolled(scroll)) return true

        val speed = if (hasShiftDown()) 1.0 else 7.0
        chat.hud.scroll((scroll * speed).toFloat())
        return true
    }

    override fun mouseClicked(mouseX: Double, mouseY: Double, button: Int): Boolean {
        if (inputState.mouseClicked(mouseX, mouseY, button)) {
            return true
        }
        if (super.mouseClicked(mouseX, mouseY, button)) {
            if (!inputState.isMouseOver(mouseX, mouseY)) setDragging(false)
            return true
        }
        if (button != InputConstants.MOUSE_BUTTON_LEFT) return false

        selectedMessage = chat.hud.messageAt(mouseX.toFloat(), mouseY.toFloat())?.message
        val style = styleAt(mouseX, mouseY) ?: return false
        if (!handleComponentClicked(style)) return false

        initialText = inputText
        return true
    }

    override fun insertText(text: String, replace: Boolean) {
        setInputText(if (replace) text else inputText + text)
    }

    fun moveInHistory(offset: Int) {
        val entry = chat.history.move(offset) ?: return
        setInputText(entry.text)
        chat.pipelines[entry.pipeline]?.let { chat.pipeline = it }
    }

    override fun renderBackground(graphics: GuiGraphics, mouseX: Int, mouseY: Int, delta: Float) {}

    override fun startScreen() {}

    override fun onTickScreen(
        graphics: GuiGraphics,
        mouseX: Int,
        mouseY: Int,
        delta: Float
    ) {
        inputState.render(graphics, mouseX, mouseY)

        val style = styleAt(mouseX.toDouble(), mouseY.toDouble())
        if (style?.hoverEvent != null) {
            graphics.renderComponentHoverEffect(font, style, mouseX, mouseY)
        }
    }

    override fun isPauseScreen() = false

    override fun updateNarrationState(output: NarrationElementOutput) {
        output.add(NarratedElementType.TITLE, title)
        output.add(NarratedElementType.USAGE, USAGE_TEXT)

        val text = inputText
        if (text.isNotEmpty()) {
            output.nest().add(NarratedElementType.TITLE, Component.translatable("chat_screen.message", text))
        }
    }

    private fun styleAt(mouseX: Double, mouseY: Double): Style? =
        chat.hud.hit(mouseX.toFloat(), mouseY.toFloat())?.style

    fun handleChatInput(text: String) {
        val message = normalizeChatMessage(text)
        if (message.isEmpty()) return

        if (message.startsWith('/')) {
            MinecraftClient.player?.connection?.sendCommand(message.substring(1))
            chat.history.append()
        } else {
            chat.sendMessage(message)
        }

        setInputText("")
        if (chat.client.options.chatInputSendClosesChat) {
            MinecraftClient.setScreen(null)
        }
    }

    fun normalizeChatMessage(text: String): String =
        StringUtil.trimChatMessage(StringUtils.normalizeSpace(text.trim { it <= ' ' }))

    companion object {
        private const val MAX_INPUT_LINES = 3
        private const val VISIBLE_INPUT_LINES = 2
        private val USAGE_TEXT: Component = Component.translatable("chat_screen.usage")
    }
}
