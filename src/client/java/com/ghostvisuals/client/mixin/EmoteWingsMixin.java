package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.cosmetics.Back;
import com.ghostvisuals.client.emote.Emotes;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.WingsLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The elytra lean with the back during a dance and make room for wings from the cosmetics. */
@Mixin(WingsLayer.class)
public class EmoteWingsMixin {
    private static final String SUBMIT = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/HumanoidRenderState;FF)V";

    @Inject(method = SUBMIT, at = @At("HEAD"), cancellable = true)
    private void ghostvisuals$lean(PoseStack pose, SubmitNodeCollector collector, int light, HumanoidRenderState state, float yRot, float xRot, CallbackInfo ci) {
        if (state instanceof AvatarRenderState worn && Back.replacesElytra(worn.id)) {
            ci.cancel();
            return;
        }
        pose.pushPose();
        if (state instanceof AvatarRenderState avatar) Emotes.back(avatar.id, pose, state.walkAnimationPos, state.walkAnimationSpeed);
    }

    @Inject(method = SUBMIT, at = @At("RETURN"))
    private void ghostvisuals$straighten(PoseStack pose, SubmitNodeCollector collector, int light, HumanoidRenderState state, float yRot, float xRot, CallbackInfo ci) {
        pose.popPose();
    }
}
