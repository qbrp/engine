package org.lain.engine.client.render.ui.chat

import net.minecraft.client.gui.GuiGraphics
import org.lain.engine.client.chat.ChatBar
import org.lain.engine.client.chat.ChatBarSection
import org.lain.engine.client.mc.MinecraftClient
import org.lain.engine.client.render.EXCLAMATION_RED
import org.lain.engine.client.render.MENTION
import org.lain.engine.client.render.Rect2
import org.lain.engine.client.render.ui.drawEngineSprite
import org.lain.engine.mc.Text
import org.lain.engine.mc.literalText
import org.lain.engine.util.Color

data class ChatChannelButton(val textWidth: Int, val rect: Rect2, val text: Text, val section: ChatBarSection)

data class ChatBarUi(
    val chatBar: ChatBar,
    var buttons: List<ChatChannelButton> = listOf()
) {
    private val padding = 2f
    private val buttonSpacing = 2f
    private val iconReserve = 10f

    private var sections = chatBar.sections

    val height get() = MinecraftClient.font.lineHeight + (padding * 2)
    var width = 0f
        private set

    fun measure() {
        val textRenderer = MinecraftClient.font
        var cursorX = 0f
        val result = mutableListOf<ChatChannelButton>()

        sections.forEach { (_, section) ->
            val text = literalText(section.channel.name)
            val textWidth = textRenderer.width(text)

            val buttonWidth = textWidth + padding * 2 + iconReserve

            val rect = Rect2(
                cursorX,
                0f,
                cursorX + buttonWidth,
                height
            )

            result += ChatChannelButton(
                textWidth,
                rect,
                text,
                section
            )

            cursorX += buttonWidth + buttonSpacing
        }

        buttons = result
        width = if (cursorX > 0f) cursorX - buttonSpacing else 0f
    }

    fun onClick(mouseX: Float, mouseY: Float) {
        buttons.forEach {
            val rect = it.rect
            if (mouseX in rect.x1..rect.x2 && mouseY in rect.y1..rect.y2) {
                chatBar.toggleHide(it.section.channel.id)
                chatBar.chat.client.audioManager.playUiNotificationSound()
            }
        }
    }

    fun renderChatChannelsBar(context: GuiGraphics, mouseX: Float, mouseY: Float) {
        val client = MinecraftClient

        val textRenderer = client.font
        val background = client.options.getBackgroundColor(Int.MIN_VALUE)

        buttons
            .forEach { button ->
                val rect = button.rect
                val x1 = rect.x1.toInt()
                val y1 = rect.y1.toInt()
                val x2 = rect.x2.toInt()
                val y2 = rect.y2.toInt()

                var color = if (mouseX in rect.x1..rect.x2 && mouseY in rect.y1..rect.y2) {
                    Color.WHITE
                } else {
                    Color.GRAY
                }
                if (button.section.hide) {
                    color = color.blend(Color.DARK_RED, 0.5f)
                }

                val rectWidth = x2 - x1

                context.fill(x1, y1, x2, y2, background)
                context.drawString(
                    textRenderer,
                    button.text,
                    x1 + padding.toInt(),
                    y1 + padding.toInt(),
                    color.integer
                )

                if (button.section.unread) {
                    val iconSize = 8f

                    val mentioned = button.section.mentioned
                    val sprite = if (mentioned) MENTION else EXCLAMATION_RED

                    context.drawEngineSprite(
                        sprite,
                        x1 + rectWidth - iconSize - 2f,
                        y1 + padding,
                        iconSize,
                        iconSize
                    )
                }
            }
    }
}
