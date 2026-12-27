package com.astravisuals.client.mixin;

import com.astravisuals.client.module.modules.visuals.Sky;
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
    private static FogParameters astravisuals$fog(FogParameters original, Camera camera, FogRenderer.FogMode mode) {
        return astravisuals$clear(camera) ? Sky.scaleFog(original, mode == FogRenderer.FogMode.FOG_SKY) : original;
    }

    @ModifyReturnValue(method = "computeFogColor", at = @At("RETURN"))
    private static Vector4f astravisuals$color(Vector4f original, Camera camera, float partial, ClientLevel level, int distance, float darken) {
        Integer color = astravisuals$clear(camera) ? Sky.fogColor() : null;
        return color == null ? original : new Vector4f((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, original.w);
    }

    /** Water, lava, snow and blindness keep the fog of the game. */
    private static boolean astravisuals$clear(Camera camera) {
        return camera.getFluidInCamera() == FogType.NONE && !(camera.getEntity() instanceof LivingEntity living
                && (living.hasEffect(MobEffects.BLINDNESS) || living.hasEffect(MobEffects.DARKNESS)));
    }
}
