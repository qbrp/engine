package org.lain.engine.client.render.ui.hud

import icyllis.modernui.view.Gravity
import icyllis.modernui.widget.FrameLayout
import org.lain.engine.client.GameSession
import org.lain.engine.client.render.ui.modern.ListProjection
import org.lain.engine.client.render.ui.chat.ChatFieldView
import java.lang.AutoCloseable

class GameSessionHud(
    private val hud: HudLayer,
    private val gameSession: GameSession,
) : AutoCloseable {
    private val context = hud.context
    private val chatFieldViews = ListProjection(gameSession.chatFields) { ChatFieldView(context, this) }

    init {
        hud.post {
            hud.addView(
                ChatFieldView(context, gameSession.baseChatField),
                FrameLayout.LayoutParams(
                    hud.dp(400f),
                    hud.dp(220f),
                    Gravity.BOTTOM or Gravity.LEFT,
                ).apply {
                    bottomMargin = hud.dp(12f)
                },
            )
        }
    }

    override fun close() {
        hud.post { hud.removeAllViews() }
        chatFieldViews.close()
    }
}