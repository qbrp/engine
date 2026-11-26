package org.lain.engine.client.render.ui.chat

import net.minecraft.client.gui.ComponentPath
import net.minecraft.client.gui.GuiGraphics
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.narration.NarratedElementType
import net.minecraft.client.gui.narration.NarrationElementOutput
import net.minecraft.client.gui.navigation.FocusNavigationEvent
import net.minecraft.client.sounds.SoundManager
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

class ChatBarWidget(val chatBar: ChatBar) : AbstractWidget(0, 0, 0, 0, literalText("Каналы чата")) {
    var buttons: List<ChatChannelButton> = emptyList()
        private set

    private val padding = 2f
    private val buttonSpacing = 2f
    private val iconReserve = 10f

    init {
        measure()
    }

    private fun measure() {
        val textRenderer = MinecraftClient.font
        height = textRenderer.lineHeight + (padding * 2).toInt()
        var cursorX = 0f
        val result = mutableListOf<ChatChannelButton>()

        chatBar.sections.forEach { (_, section) ->
            val text = literalText(section.channel.name)
            val textWidth = textRenderer.width(text)

            val buttonWidth = textWidth + padding * 2 + iconReserve

            val rect = Rect2(
                cursorX,
                0f,
                cursorX + buttonWidth,
                height.toFloat()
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
        width = if (cursorX > 0f) (cursorX - buttonSpacing).toInt() else 0
    }

    override fun clicked(mouseX: Double, mouseY: Double): Boolean =
        super.clicked(mouseX, mouseY) && buttonAt(mouseX - x, mouseY - y) != null

    override fun onClick(mouseX: Double, mouseY: Double) {
        buttonAt(mouseX - x, mouseY - y)?.let { chatBar.toggleHide(it.section.channel.id) }
    }

    override fun playDownSound(soundManager: SoundManager) {
        chatBar.chat.client.audioManager.playUiNotificationSound()
    }

    override fun nextFocusPath(event: FocusNavigationEvent): ComponentPath? = null

    override fun updateWidgetNarration(output: NarrationElementOutput) {
        output.add(NarratedElementType.TITLE, message)
    }

    override fun renderWidget(context: GuiGraphics, mouseX: Int, mouseY: Int, partialTick: Float) {
        context.pose().pushPose()
        context.pose().translate(x.toFloat(), y.toFloat(), 0f)
        try {
            renderChatChannelsBar(context, (mouseX - x).toFloat(), (mouseY - y).toFloat())
        } finally {
            context.pose().popPose()
        }
    }

    private fun buttonAt(mouseX: Double, mouseY: Double): ChatChannelButton? = buttons.firstOrNull {
        mouseX >= it.rect.x1 && mouseX < it.rect.x2 && mouseY >= it.rect.y1 && mouseY < it.rect.y2
    }

    private fun renderChatChannelsBar(context: GuiGraphics, mouseX: Float, mouseY: Float) {
        val client = MinecraftClient

        val textRenderer = client.font
        val background = client.options.getBackgroundColor(Int.MIN_VALUE)
        val hoveredButton = buttonAt(mouseX.toDouble(), mouseY.toDouble())

        buttons
            .forEach { button ->
                val rect = button.rect
                val x1 = rect.x1.toInt()
                val y1 = rect.y1.toInt()
                val x2 = rect.x2.toInt()
                val y2 = rect.y2.toInt()

                var color = if (button === hoveredButton) {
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
