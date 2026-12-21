package com.astravisuals.client.mixin;

import com.astravisuals.client.module.Fullbright;
import com.astravisuals.client.module.modules.visuals.Sky;
import net.minecraft.client.renderer.LightmapRenderStateExtractor;
import net.minecraft.client.renderer.state.LightmapRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LightmapRenderStateExtractor.class)
abstract class AmbienceLightMixin {
    // Only the final return follows a fresh lightmap calculation.
    @Inject(method = "extract", at = @At("TAIL"))
    private void ghost$dimWorld(LightmapRenderState state, float partialTick, CallbackInfo ci) {
        // A nonzero Darkness setting takes precedence over our Fullbright.
        float amount = Sky.worldDarkness();
        if (amount > 0f) {
            float light = 1f - 0.88f * amount;
            state.skyFactor *= light;
            state.blockFactor *= 1f - 0.55f * amount;
            state.ambientColor = new org.joml.Vector3f(state.ambientColor).mul(light);
            state.nightVisionEffectIntensity *= 1f - amount;
            state.brightness = Math.min(1f, state.brightness) * (1f - amount);
        } else if (Fullbright.active()) {
            state.nightVisionEffectIntensity = 1f;
            state.brightness = 1f;
            state.darknessEffectScale = 0f;
        }
    }
}
