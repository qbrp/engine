package org.lain.engine.client.mixin;

import com.daqem.yamlconfig.client.gui.screen.ConfigScreen;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Overlay;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionResult;
import org.jetbrains.annotations.Nullable;
import org.lain.engine.client.mc.ClientMixin;
import org.lain.engine.client.mixin.screen.TitleScreenAccessor;
import org.lain.engine.client.render.ui.EngineTitleMenu;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public abstract class MinecraftMixin {
    @Shadow @Nullable public LocalPlayer player;

    @Shadow @Nullable public MultiPlayerGameMode gameMode;

    @Shadow protected abstract boolean startAttack();

    @Shadow
    private @org.jspecify.annotations.Nullable Overlay overlay;

    @Shadow
    public abstract void setScreen(@org.jspecify.annotations.Nullable Screen screen);

    @Shadow
    @org.jspecify.annotations.Nullable
    public Screen screen;

    @Shadow
    @org.jspecify.annotations.Nullable
    public ClientLevel level;

    @Inject(
            method = "setScreen",
            at = @At("HEAD"),
            cancellable = true
    )
    public void engine$invokeOptionsChangedListener(Screen screen, CallbackInfo ci) {
        if (this.screen instanceof ConfigScreen && screen == null) {
            ClientMixin.INSTANCE.onYamlConfigScreenClosed();
        } else if (screen instanceof TitleScreen titleScreen && !(this.screen instanceof EngineTitleMenu)) {
            ClientMixin.INSTANCE.openEngineTitleMenu(((TitleScreenAccessor)titleScreen).engine$isFading());
            ci.cancel();
        } else if (screen == null && level == null) {
            ClientMixin.INSTANCE.openEngineTitleMenu(false);
            ci.cancel();
        }
    }

    @Inject(
            method = "continueAttack",
            at = @At("HEAD"),
            cancellable = true
    )
    public void engine$handleBlockBreaking(boolean breaking, CallbackInfo ci) {
        ClientMixin mixinAccess = ClientMixin.INSTANCE;
        if (!mixinAccess.canBreakBlocks()) {
            ci.cancel();
        }
    }

    @Inject(
            method = "startAttack",
            at = @At("HEAD"),
            cancellable = true
    )
    public void engine$doAttack(CallbackInfoReturnable<Boolean> cir) {
        ClientMixin mixinAccess = ClientMixin.INSTANCE;
        if (mixinAccess.predictItemLeftClickInteraction()) {
            cir.cancel();
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "startUseItem", at = @At("HEAD"))
    private void engine$beginUseItem(CallbackInfo ci) {
        ClientMixin.INSTANCE.getKeybindManager().resetUseInput();
    }

    @ModifyExpressionValue(
            method = "startUseItem",
            at = {
                    @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;interactAt(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/EntityHitResult;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;"),
                    @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;interact(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;"),
                    @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;useItemOn(Lnet/minecraft/client/player/LocalPlayer;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;"),
                    @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;useItem(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;")
            },
            require = 4
    )
    private InteractionResult engine$trackUseItemResult(InteractionResult result) {
        return ClientMixin.INSTANCE.getKeybindManager().onUseItemResult(result);
    }

    @Inject(method = "startUseItem", at = @At("TAIL"))
    private void engine$useItemPassed(CallbackInfo ci) {
        // Последний выход достигается после обеих рук; успехи и запреты выходят раньше.
        if (gameMode != null && !gameMode.isDestroying() && player != null && !player.isHandsBusy()) {
            ClientMixin.INSTANCE.getKeybindManager().onUseItemPassed();
        }
    }

    @Inject(
            method = "disconnect(Lnet/minecraft/client/gui/screens/Screen;Z)V",
            at = @At("HEAD")
    )
    public void engine$disconnect(Screen screen, boolean transferring, CallbackInfo ci) {
        ClientMixin.INSTANCE.onDisconnect();
    }
}
