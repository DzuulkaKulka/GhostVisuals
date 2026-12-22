package com.astravisuals.client.mixin;

import com.astravisuals.client.module.modules.visuals.AspectRatio;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;

@Mixin(Camera.class)
public class AspectRatioMixin {
    // near, far, fov, width, height
    @ModifyArgs(method = "setupPerspective", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/Projection;setupPerspective(FFFFF)V"))
    private void ghostvisuals$world(Args args) {
        float width = args.get(3), height = args.get(4);
        args.set(3, height * AspectRatio.ratio(width / height));
    }

    @ModifyArg(method = "createProjectionMatrixForCulling", at = @At(value = "INVOKE",
            target = "Lorg/joml/Matrix4f;perspective(FFFFZ)Lorg/joml/Matrix4f;"), index = 1)
    private float ghostvisuals$culling(float original) {
        // never cull more than the game would
        return Math.max(original, AspectRatio.ratio(original));
    }
}
