package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.emote.Emotes;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** A dance needs free hands. */
@Mixin(ItemInHandLayer.class)
public class EmoteHandsMixin {
    @Inject(method = "submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/client/renderer/entity/state/ArmedEntityRenderState;FF)V",
            at = @At("HEAD"), cancellable = true)
    private void ghostvisuals$putAway(PoseStack pose, SubmitNodeCollector collector, int light, ArmedEntityRenderState state, float yRot, float xRot, CallbackInfo ci) {
        if (state instanceof AvatarRenderState avatar && Emotes.emptyHands(avatar.id)) ci.cancel();
    }
}
