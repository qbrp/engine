package org.lain.engine.client.render.ui.hud

import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.ChatScreen
import org.lain.engine.client.render.ScreenRenderer

fun registerHudRenderEvent(
    client: Minecraft,
    screenRenderer: ScreenRenderer,
) {
    HudRenderCallback.EVENT.register { context, tickCounter ->
        val deltaTick = tickCounter.realtimeDeltaTicks
        context.pose().pushPose()
        screenRenderer.isFirstPerson = !client.gameRenderer.mainCamera.isDetached
        screenRenderer.chatOpen = client.screen is ChatScreen
        screenRenderer.renderScreen(context, deltaTick)
        context.pose().popPose()
    }
}
