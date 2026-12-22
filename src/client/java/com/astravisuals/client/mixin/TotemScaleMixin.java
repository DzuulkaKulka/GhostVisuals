package com.astravisuals.client.mixin;

import com.astravisuals.client.module.modules.visuals.TotemCustomizer;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.ScreenEffectRenderer;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ScreenEffectRenderer.class)
public class TotemScaleMixin {
    @Shadow private ItemStack itemActivationItem;

    @Inject(method = "renderItemActivationAnimation", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;scale(FFF)V", shift = At.Shift.AFTER))
    private void ghostvisuals$size(CallbackInfo ci, @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) PoseStack pose) {
        float s = TotemCustomizer.scale(itemActivationItem);
        if (s != 1f) pose.scale(s, s, s);
    }
}
