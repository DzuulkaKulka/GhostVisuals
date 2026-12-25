package com.astravisuals.client.mixin;

import com.astravisuals.client.module.modules.visuals.AspectRatio;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(GameRenderer.class)
public class AspectRatioMixin {
    @Unique private boolean ghostvisuals$forCulling;

    @Inject(method = "getProjectionMatrixForCulling", at = @At("HEAD"))
    private void ghostvisuals$cullingStart(float fov, CallbackInfoReturnable<Matrix4f> cir) {
        ghostvisuals$forCulling = true;
    }

    @Inject(method = "getProjectionMatrixForCulling", at = @At("RETURN"))
    private void ghostvisuals$cullingEnd(float fov, CallbackInfoReturnable<Matrix4f> cir) {
        ghostvisuals$forCulling = false;
    }

    @ModifyArg(method = "getProjectionMatrix", at = @At(value = "INVOKE",
            target = "Lorg/joml/Matrix4f;perspective(FFFF)Lorg/joml/Matrix4f;"), index = 1)
    private float ghostvisuals$ratio(float original) {
        float ratio = AspectRatio.ratio(original);
        // never cull more than the game would
        return ghostvisuals$forCulling ? Math.max(original, ratio) : ratio;
    }
}
