package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.emote.Emotes;
import com.ghostvisuals.client.gui.PlayerMarks;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Flags the submissions that belong to another player: body, armor, cape. */
@Mixin(LivingEntityRenderer.class)
public class PlayerMarkStateMixin {
    private static final String SUBMIT = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;"
            + "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;"
            + "Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V";

    @Inject(method = SUBMIT, at = @At("HEAD"))
    private void ghostvisuals$playerStart(LivingEntityRenderState state, PoseStack pose, SubmitNodeCollector collector,
                                          CameraRenderState camera, CallbackInfo ci) {
        var self = Minecraft.getInstance().player;
        PlayerMarks.player(state instanceof AvatarRenderState avatar && self != null && avatar.id != self.getId() && !Emotes.preview(avatar.id));
    }

    @Inject(method = SUBMIT, at = @At("RETURN"))
    private void ghostvisuals$playerEnd(LivingEntityRenderState state, PoseStack pose, SubmitNodeCollector collector,
                                        CameraRenderState camera, CallbackInfo ci) {
        PlayerMarks.player(false);
    }
}
