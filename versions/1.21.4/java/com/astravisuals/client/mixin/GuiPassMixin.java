package com.astravisuals.client.mixin;

import com.astravisuals.client.gui.GlassBackdrop;
import com.astravisuals.client.gui.HandFx;
import com.astravisuals.client.gui.PlayerMarks;
import com.astravisuals.client.gui.ScreenFx;
import com.astravisuals.client.gui.ShardSnapshot;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public class GuiPassMixin {
    @Inject(method = "renderLevel", at = @At("HEAD"))
    private void astravisuals$beforeLevel(DeltaTracker deltaTracker, CallbackInfo ci) {
        PlayerMarks.begin();
    }

    // before the game clears the world's depth for the hand
    @Inject(method = "renderLevel", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/renderer/LevelRenderer;renderLevel(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/Camera;Lnet/minecraft/client/renderer/GameRenderer;Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;)V"))
    private void astravisuals$afterLevel(DeltaTracker deltaTracker, CallbackInfo ci) {
        HandFx.applyPlayers();
    }

    @Inject(method = "renderLevel", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/renderer/GameRenderer;renderItemInHand(Lnet/minecraft/client/Camera;FLorg/joml/Matrix4f;)V"))
    private void astravisuals$afterHand(DeltaTracker deltaTracker, CallbackInfo ci) {
        HandFx.apply();
    }

    @Inject(method = "render", at = @At(value = "NEW",
            target = "(Lnet/minecraft/client/Minecraft;Lnet/minecraft/client/renderer/MultiBufferSource$BufferSource;)Lnet/minecraft/client/gui/GuiGraphics;"))
    private void astravisuals$beforeGui(DeltaTracker deltaTracker, boolean advanceGameTime, CallbackInfo ci) {
        ScreenFx.apply();
        GlassBackdrop.beforeGui();
    }

    @Inject(method = "render", at = @At(value = "INVOKE", target = "Lorg/joml/Matrix4fStack;popMatrix()Lorg/joml/Matrix4fStack;"))
    private void astravisuals$afterGui(DeltaTracker deltaTracker, boolean advanceGameTime, CallbackInfo ci) {
        ShardSnapshot.onGuiRendered();
        com.astravisuals.client.hud.StatsSampler.frame();
    }
}
