package org.lain.engine.client.mixin.hud;

import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ChatScreen.class)
public interface ChatScreenMixin {
    @Accessor("initial")
    String engine$getInitial();
}
