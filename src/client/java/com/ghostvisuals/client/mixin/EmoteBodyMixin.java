package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.emote.Emotes;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(AvatarRenderer.class)
public class EmoteBodyMixin {
    @Inject(method = "setupRotations(Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;Lcom/mojang/blaze3d/vertex/PoseStack;FF)V",
            at = @At("TAIL"))
    private void ghostvisuals$dance(AvatarRenderState state, PoseStack pose, float bodyRot, float scale, CallbackInfo ci) {
        Emotes.body(state.id, pose, bodyRot, state.walkAnimationPos, state.walkAnimationSpeed);
    }
}
