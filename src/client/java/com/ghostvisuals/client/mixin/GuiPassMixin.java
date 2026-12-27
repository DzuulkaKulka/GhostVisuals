package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.gui.ShardSnapshot;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(GameRenderer.class)
public class GuiPassMixin {

    @Inject(method = "renderLevel(Lnet/minecraft/client/DeltaTracker;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/GameRenderer;renderItemInHand(Lnet/minecraft/client/renderer/state/level/CameraRenderState;FLorg/joml/Matrix4fc;)V",
                    shift = At.Shift.AFTER))
    private void ghostvisuals$afterHand(DeltaTracker deltaTracker, CallbackInfo ci) {
        com.ghostvisuals.client.gui.HandFx.apply();
    }

    @Inject(method = "renderLevel(Lnet/minecraft/client/DeltaTracker;)V", at = @At("HEAD"))
    private void ghostvisuals$beforeLevel(DeltaTracker deltaTracker, CallbackInfo ci) {
        com.ghostvisuals.client.gui.PlayerMarks.begin();
    }

    // before the game clears the world's depth for the hand
    @Inject(method = "renderLevel(Lnet/minecraft/client/DeltaTracker;)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/renderer/LevelRenderer;render(Lcom/mojang/blaze3d/resource/GraphicsResourceAllocator;Lnet/minecraft/client/DeltaTracker;ZLnet/minecraft/client/renderer/state/level/CameraRenderState;Lorg/joml/Matrix4fc;Lcom/mojang/blaze3d/buffers/GpuBufferSlice;Lorg/joml/Vector4f;Z)V",
                    shift = At.Shift.AFTER))
    private void ghostvisuals$afterLevel(DeltaTracker deltaTracker, CallbackInfo ci) {
        com.ghostvisuals.client.gui.HandFx.applyPlayers();
    }

    @Inject(method = "render(Lnet/minecraft/client/DeltaTracker;Z)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/render/GuiRenderer;render()V",
                    shift = At.Shift.AFTER))
    private void ghostvisuals$afterGui(DeltaTracker deltaTracker, boolean advanceGameTime, CallbackInfo ci) {
        ShardSnapshot.onGuiRendered();
        com.ghostvisuals.client.hud.StatsSampler.frame();
    }
}
