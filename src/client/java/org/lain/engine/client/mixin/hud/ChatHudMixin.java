package org.lain.engine.client.mixin.hud;

import net.minecraft.client.GuiMessageTag;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import org.lain.engine.client.mc.ClientMixin;
import org.lain.engine.client.render.ui.chat.ChatHudWrapper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ChatComponent.class)
public abstract class ChatHudMixin {
    @Unique
    private final ChatHudWrapper engine$wrapper = new ChatHudWrapper();

    /**
     * @author Lain1wakura
     * @reason Engine owns chatLegacy layout, selection, avatars, and message metadata.
     */
    @Inject(
            at = @At(value = "HEAD"),
            method = "render",
            cancellable = true
    )
    public void render(GuiGraphics guiGraphics, int currentTick, int mouseX, int mouseY, boolean focused, CallbackInfo ci) {
        this.engine$wrapper.render(guiGraphics, mouseX, mouseY, focused);
        ci.cancel();
    }

    @Inject(
            method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/components/ChatComponent;addMessageToDisplayQueue(Lnet/minecraft/client/GuiMessage;)V"
            ),
            cancellable = true
    )
    private void engine$storeVanillaMessage(Component component, MessageSignature signature, GuiMessageTag tag, CallbackInfo ci) {
        this.engine$wrapper.storeVanillaMessage(component, signature, tag);
        ci.cancel();
    }

    @Inject(method = "deleteMessage", at = @At("HEAD"), cancellable = true)
    private void engine$disableVanillaDeletion(MessageSignature signature, CallbackInfo ci) {
        ci.cancel();
    }

    @Inject(method = "clearMessages", at = @At("HEAD"))
    private void engine$clearMessages(boolean clearHistory, CallbackInfo ci) {
        ClientMixin.INSTANCE.clearMessages();
    }

    @Inject(method = "rescaleChat", at = @At("TAIL"))
    private void engine$rescaleChat(CallbackInfo ci) {}
}
