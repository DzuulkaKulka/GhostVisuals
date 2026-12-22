package com.astravisuals.client.mixin;

import com.astravisuals.client.module.CameraDistance;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Camera.class)
abstract class CameraDistanceMixin {
    @ModifyVariable(method = "getMaxZoom", at = @At("HEAD"), argsOnly = true)
    private float ghostvisuals$distance(float distance) {
        return CameraDistance.distance(distance);
    }
}
