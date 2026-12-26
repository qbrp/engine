package org.lain.engine.client.mixin.hud;

import icyllis.modernui.core.Core;
import icyllis.modernui.fragment.FragmentContainerView;
import icyllis.modernui.mc.MuiScreen;
import icyllis.modernui.mc.UIManager;
import icyllis.modernui.view.WindowGroup;
import icyllis.modernui.view.WindowManager;
import net.minecraft.client.gui.screens.Screen;
import org.lain.engine.client.render.ui.hud.HudLayer;
import org.lain.engine.client.render.ui.modern.ModernHudAccess;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = UIManager.class, remap = false)
public abstract class ModernUIManagerMixin implements ModernHudAccess {
    @Shadow protected WindowGroup mDecor;
    @Shadow private FragmentContainerView mFragmentContainerView;
    @Shadow protected volatile MuiScreen mScreen;
    @Unique private HudLayer engine$hudLayer;

    @Override
    public HudLayer getHudLayer() {
        return engine$hudLayer;
    }

    @Inject(method = "init()V", at = @At("TAIL"))
    private void engine$createHudLayer(CallbackInfo ci) {
        var params = (WindowManager.LayoutParams) mFragmentContainerView.getLayoutParams();
        params.flags |= WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL;
        mFragmentContainerView.setLayoutParams(params);

        // Тот же тип окна: HUD идёт после фрагментов, а окна PopupWindow остаются выше него.
        engine$hudLayer = new HudLayer(mDecor.getContext());
        mDecor.addView(engine$hudLayer);
        engine$hudLayer.setInteractive(mScreen != null);
    }

    @Inject(method = "initScreen", at = @At("TAIL"))
    private void engine$activateHud(MuiScreen screen, CallbackInfo ci) {
        engine$updateHudInteraction();
    }

    @Inject(method = "removed", at = @At("TAIL"))
    private void engine$deactivateHud(Screen screen, CallbackInfo ci) {
        engine$updateHudInteraction();
    }

    @Unique
    private void engine$updateHudInteraction() {
        Core.getUiHandler().post(() -> {
            // Экран мог снова смениться до обработки очереди UI-потока.
            if (engine$hudLayer != null) engine$hudLayer.setInteractive(mScreen != null);
        });
    }

    @Inject(method = "finish()V", at = @At("HEAD"))
    private void engine$destroyHudLayer(CallbackInfo ci) {
        if (engine$hudLayer != null) {
            engine$hudLayer.setInteractive(false);
            engine$hudLayer.removeAllViews();
            mDecor.removeView(engine$hudLayer);
            engine$hudLayer = null;
        }
    }
}
