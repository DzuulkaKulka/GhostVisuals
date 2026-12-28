package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.emote.Emotes;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidModel.class)
public class EmoteModelMixin {
    @Inject(method = "setupAnim(Lnet/minecraft/client/renderer/entity/state/HumanoidRenderState;)V", at = @At("TAIL"))
    private void ghostvisuals$dance(HumanoidRenderState state, CallbackInfo ci) {
        if (state instanceof AvatarRenderState avatar) Emotes.limbs(avatar.id, (HumanoidModel<?>) (Object) this, state.walkAnimationPos, state.walkAnimationSpeed);
    }
}
