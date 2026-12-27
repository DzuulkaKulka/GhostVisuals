package com.astravisuals.client.mixin;

import com.astravisuals.client.module.modules.visuals.Sky;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FogRenderer.class)
public abstract class FogMixin {
    /** Ambience fog strength: the finished distances, right before they are written for the shaders. */
    @Inject(method = "setupFog", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/RenderSystem;getDevice()Lcom/mojang/blaze3d/systems/GpuDevice;"))
    private void astravisuals$fog(Camera camera, int renderDistance, DeltaTracker tracker, float partial,
                                  ClientLevel level, CallbackInfoReturnable<Vector4f> cir, @Local FogData data) {
        Sky.scaleFog(data);
    }

    @ModifyReturnValue(method = "computeFogColor", at = @At("RETURN"))
    private Vector4f astravisuals$color(Vector4f original) {
        return Sky.fogColor(original);
    }
}
