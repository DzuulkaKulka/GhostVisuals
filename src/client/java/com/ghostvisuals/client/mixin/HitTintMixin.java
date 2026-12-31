package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.module.modules.visuals.HitTint;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Points the model of a target you have just hit at our tint instead of the red one. */
@Mixin(LivingEntityRenderer.class)
public class HitTintMixin {
    //#if 26.2
    private static final String DRAW = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;"
            + "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;"
            + "Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V";
    //#endif
    //#if 1.21.11
    //$ private static final String DRAW = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;"
    //$         + "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;"
    //$         + "Lnet/minecraft/client/renderer/state/CameraRenderState;)V";
    //#endif
    //#if 1.21.4
    //$ private static final String DRAW = "render(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;"
    //$         + "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V";
    //#endif

    // in two parts, because the porter renames the whole word
    @Inject(method = "extract" + "RenderState(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V",
            at = @At("TAIL"))
    private void ghostvisuals$read(LivingEntity entity, LivingEntityRenderState state, float partial, CallbackInfo ci) {
        ((HitTint.State) state).ghost$hitTint(HitTint.coords(entity));
    }

    @Inject(method = "getOverlayCoords", at = @At("HEAD"), cancellable = true)
    private static void ghostvisuals$tint(LivingEntityRenderState state, float white, CallbackInfoReturnable<Integer> cir) {
        int coords = ((HitTint.State) state).ghost$hitTint();
        if (coords >= 0) cir.setReturnValue(coords);
    }

    @Inject(method = DRAW, at = @At("HEAD"))
    private void ghostvisuals$start(CallbackInfo ci, @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) LivingEntityRenderState state) {
        HitTint.current = ((HitTint.State) state).ghost$hitTint();
    }

    @Inject(method = DRAW, at = @At("RETURN"))
    private void ghostvisuals$end(CallbackInfo ci) {
        HitTint.current = -1;
    }
}
