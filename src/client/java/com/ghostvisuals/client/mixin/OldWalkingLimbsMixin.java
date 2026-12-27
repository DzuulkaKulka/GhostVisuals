package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.module.modules.player.OldWalking;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** No walking swing in arms and legs; hitting, sneaking and swimming keep their own movement. */
@Mixin(LivingEntityRenderer.class)
public class OldWalkingLimbsMixin {
    // Split in two: the older versions rename the screen method of the same name, and this one keeps its name.
    @Inject(method = "extract" + "RenderState(Lnet/minecraft/world/entity/LivingEntity;"
            + "Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;F)V", at = @At("RETURN"))
    private void ghostvisuals$still(LivingEntity entity, LivingEntityRenderState state, float delta, CallbackInfo ci) {
        if (OldWalking.still(entity)) state.walkAnimationSpeed = 0f;
    }
}
