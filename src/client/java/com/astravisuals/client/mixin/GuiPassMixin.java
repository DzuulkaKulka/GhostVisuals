package com.astravisuals.client.mixin;

import com.astravisuals.client.gui.ShardSnapshot;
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
    private void astravisuals$afterHand(DeltaTracker deltaTracker, CallbackInfo ci) {
        com.astravisuals.client.gui.HandFx.apply();
    }

    @Inject(method = "render(Lnet/minecraft/client/DeltaTracker;Z)V",
            at = @At(value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/render/GuiRenderer;render()V",
                    shift = At.Shift.AFTER))
    private void astravisuals$afterGui(DeltaTracker deltaTracker, boolean advanceGameTime, CallbackInfo ci) {
        ShardSnapshot.onGuiRendered();
        com.astravisuals.client.hud.StatsSampler.frame();
    }
}
