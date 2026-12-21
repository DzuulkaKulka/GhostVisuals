package com.astravisuals.client.mixin;

import com.astravisuals.client.module.Freelook;
import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Camera.class)
abstract class FreelookMixin {
    @ModifyVariable(method = "setRotation", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float ghostvisuals$yaw(float yaw) {
        return Freelook.cameraYaw(yaw);
    }

    @ModifyVariable(method = "setRotation", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private float ghostvisuals$pitch(float pitch) {
        return Freelook.cameraPitch(pitch);
    }
}
