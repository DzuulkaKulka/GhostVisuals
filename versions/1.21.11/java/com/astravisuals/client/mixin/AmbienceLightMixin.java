package com.astravisuals.client.mixin;

import com.astravisuals.client.module.Fullbright;
import com.astravisuals.client.module.modules.visuals.Sky;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** The numbers of the light map, in the order in which the game writes them. */
@Mixin(LightTexture.class)
abstract class AmbienceLightMixin {
    private static final String PUT = "Lcom/mojang/blaze3d/buffers/Std140Builder;putFloat(F)Lcom/mojang/blaze3d/buffers/Std140Builder;";

    @ModifyArg(method = "updateLightTexture", at = @At(value = "INVOKE", target = PUT, ordinal = 0))
    private float ghost$ambient(float value) {
        return value * (1f - 0.88f * Sky.worldDarkness());
    }

    @ModifyArg(method = "updateLightTexture", at = @At(value = "INVOKE", target = PUT, ordinal = 1))
    private float ghost$sky(float value) {
        return value * (1f - 0.88f * Sky.worldDarkness());
    }

    @ModifyArg(method = "updateLightTexture", at = @At(value = "INVOKE", target = PUT, ordinal = 2))
    private float ghost$block(float value) {
        return value * (1f - 0.55f * Sky.worldDarkness());
    }

    @ModifyArg(method = "updateLightTexture", at = @At(value = "INVOKE", target = PUT, ordinal = 3))
    private float ghost$nightVision(float value) {
        float amount = Sky.worldDarkness();
        return amount > 0f ? value * (1f - amount) : Fullbright.active() ? 1f : value;
    }

    @ModifyArg(method = "updateLightTexture", at = @At(value = "INVOKE", target = PUT, ordinal = 4))
    private float ghost$darknessEffect(float value) {
        return Sky.worldDarkness() <= 0f && Fullbright.active() ? 0f : value;
    }

    @ModifyArg(method = "updateLightTexture", at = @At(value = "INVOKE", target = PUT, ordinal = 6))
    private float ghost$brightness(float value) {
        float amount = Sky.worldDarkness();
        return amount > 0f ? Math.min(1f, value) * (1f - amount) : Fullbright.active() ? 1f : value;
    }
}
