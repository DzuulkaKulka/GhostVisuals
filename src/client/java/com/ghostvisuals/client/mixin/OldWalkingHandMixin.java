package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.module.modules.player.OldWalking;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Your own hand does not bob while you walk. The camera keeps its bobbing. */
@Mixin(GameRenderer.class)
public class OldWalkingHandMixin {
    @Inject(method = "renderItemInHand", at = @At("HEAD"))
    private void ghostvisuals$start(CallbackInfo ci) {
        OldWalking.hand(true);
    }

    @Inject(method = "renderItemInHand", at = @At("RETURN"))
    private void ghostvisuals$end(CallbackInfo ci) {
        OldWalking.hand(false);
    }

    @Inject(method = "bobView", at = @At("HEAD"), cancellable = true)
    private void ghostvisuals$still(CallbackInfo ci) {
        if (OldWalking.stillHand()) ci.cancel();
    }
}
