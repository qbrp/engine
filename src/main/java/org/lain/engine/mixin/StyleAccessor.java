package org.lain.engine.mixin;

import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Style.class)
public interface StyleAccessor {
    @Invoker("<init>")
    static Style engine$create(
            @Nullable TextColor textColor,
            @Nullable Boolean boolean_,
            @Nullable Boolean boolean2,
            @Nullable Boolean boolean3,
            @Nullable Boolean boolean4,
            @Nullable Boolean boolean5,
            @Nullable ClickEvent clickEvent,
            @Nullable HoverEvent hoverEvent,
            @Nullable String string,
            @Nullable ResourceLocation resourceLocation
    ) {
        throw new AssertionError();
    }
}
