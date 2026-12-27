package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.module.Zoom;
//#if 26.2
import net.minecraft.client.Camera;
//#else
//$ import net.minecraft.client.Camera;
//$ import net.minecraft.client.renderer.GameRenderer;
//#endif
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Only the world comes closer: the hand has a field of view of its own. */
//#if 26.2
@Mixin(Camera.class)
abstract class ZoomFovMixin {
    @Inject(method = "calculateFov", at = @At("RETURN"), cancellable = true)
    private void ghostvisuals$zoom(float partial, CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(Zoom.fov(cir.getReturnValueF()));
    }
}
//#else
//$ @Mixin(GameRenderer.class)
//$ abstract class ZoomFovMixin {
//$     @Inject(method = "getFov", at = @At("RETURN"), cancellable = true)
//$     private void ghostvisuals$zoom(Camera camera, float partial, boolean world, CallbackInfoReturnable<Float> cir) {
//$         if (world) cir.setReturnValue(Zoom.fov(cir.getReturnValueF()));
//$     }
//$ }
//#endif
