package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.module.modules.visuals.Sky;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.FogParameters;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.material.FogType;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FogRenderer.class)
public abstract class FogMixin {
    @ModifyReturnValue(method = "setupFog", at = @At("RETURN"))
    private static FogParameters ghostvisuals$fog(FogParameters original, Camera camera, FogRenderer.FogMode mode) {
        return ghostvisuals$clear(camera) ? Sky.scaleFog(original, mode == FogRenderer.FogMode.FOG_SKY) : original;
    }

    @ModifyReturnValue(method = "computeFogColor", at = @At("RETURN"))
    private static Vector4f ghostvisuals$color(Vector4f original, Camera camera, float partial, ClientLevel level, int distance, float darken) {
        return ghostvisuals$clear(camera) || camera.getFluidInCamera() == FogType.WATER ? Sky.fogColor(original) : original;
    }

    /** Water, lava, snow and blindness keep the fog of the game. */
    private static boolean ghostvisuals$clear(Camera camera) {
        return camera.getFluidInCamera() == FogType.NONE && !(camera.getEntity() instanceof LivingEntity living
                && (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS)));
    }
}
