package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.emote.Emotes;
import com.ghostvisuals.client.gui.PlayerMarks;
import com.ghostvisuals.compat.MarkBuffers;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.entity.state.PlayerRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** While another player is drawn (body, armor, cape), the shapes also go to the marks. */
@Mixin(LivingEntityRenderer.class)
public class PlayerMarkStateMixin {
    private static final String RENDER = "render(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;"
            + "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V";

    @ModifyVariable(method = RENDER, at = @At("HEAD"), argsOnly = true)
    private MultiBufferSource ghostvisuals$both(MultiBufferSource buffers, LivingEntityRenderState state) {
        var self = Minecraft.getInstance().player;
        boolean other = state instanceof PlayerRenderState player && self != null && player.id != self.getId() && !Emotes.preview(player.id);
        PlayerMarks.player(other);
        return other ? new MarkBuffers(buffers) : buffers;
    }

    @Inject(method = RENDER, at = @At("RETURN"))
    private void ghostvisuals$playerEnd(LivingEntityRenderState state, PoseStack pose, MultiBufferSource buffers, int light, CallbackInfo ci) {
        PlayerMarks.player(false);
        MarkBuffers.finish();
    }
}
