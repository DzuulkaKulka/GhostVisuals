package com.astravisuals.client.mixin;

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
        float amount = Sky.worldDarkness();
        if (amount <= 0f) return;
        state.skyFactor *= 1f - 0.88f * amount;
        state.blockFactor *= 1f - 0.55f * amount;
        state.brightness *= 1f - amount;
    }
}
