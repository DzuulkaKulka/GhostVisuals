package com.astravisuals.client.mixin;

import com.astravisuals.client.module.modules.visuals.AspectRatio;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public class AspectRatioMixin {
    @Unique private boolean ghostvisuals$hand;

    // the hand keeps its shape, as in the newer games
    @Inject(method = "renderItemInHand", at = @At("HEAD"))
    private void ghostvisuals$handStart(CallbackInfo ci) {
        ghostvisuals$hand = true;
    }

    @Inject(method = "renderItemInHand", at = @At("RETURN"))
    private void ghostvisuals$handEnd(CallbackInfo ci) {
        ghostvisuals$hand = false;
    }

    // the same view is used to leave out what cannot be seen
    @ModifyArg(method = "getProjectionMatrix", at = @At(value = "INVOKE",
            target = "Lorg/joml/Matrix4f;perspective(FFFF)Lorg/joml/Matrix4f;"), index = 1)
    private float ghostvisuals$ratio(float original) {
        return ghostvisuals$hand ? original : AspectRatio.ratio(original);
    }
}
