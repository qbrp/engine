package org.lain.engine.client.render.ui.modern

import icyllis.modernui.mc.UIManager
import org.lain.engine.client.render.ui.hud.HudLayer

interface ModernHudAccess {
    val hudLayer: HudLayer?
}

object ModernUiAccess {
    fun hudLayer(): HudLayer {
        return checkNotNull((UIManager.getInstance() as ModernHudAccess).hudLayer) {
            "ModernUI HUD is not initialized"
        }
    }
}
