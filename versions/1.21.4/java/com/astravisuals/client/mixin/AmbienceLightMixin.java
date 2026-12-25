package com.astravisuals.client.mixin;

import com.astravisuals.client.module.Fullbright;
import com.astravisuals.client.module.modules.visuals.Sky;
import net.minecraft.client.renderer.CompiledShaderProgram;
import net.minecraft.client.renderer.LightTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.llamalad7.mixinextras.sugar.Local;

@Mixin(LightTexture.class)
abstract class AmbienceLightMixin {
    // all numbers of the light map are set by now, and nothing is drawn yet
    @Inject(method = "updateLightTexture", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/pipeline/TextureTarget;bindWrite(Z)V"))
    private void ghost$dimWorld(float partialTick, CallbackInfo ci, @Local CompiledShaderProgram light) {
        float amount = Sky.worldDarkness();
        if (amount > 0f) {
            scale(light, "SkyFactor", 1f - 0.88f * amount);
            scale(light, "BlockFactor", 1f - 0.55f * amount);
            scale(light, "AmbientLightFactor", 1f - 0.88f * amount);
            scale(light, "NightVisionFactor", 1f - amount);
            scale(light, "BrightnessFactor", 1f - amount);
        } else if (Fullbright.active()) {
            light.safeGetUniform("NightVisionFactor").set(1f);
            light.safeGetUniform("BrightnessFactor").set(1f);
            light.safeGetUniform("DarknessScale").set(0f);
        }
    }

    private static void scale(CompiledShaderProgram light, String name, float by) {
        var uniform = light.getUniform(name);
        if (uniform != null) uniform.set(Math.min(uniform.getFloatBuffer().get(0), name.equals("BrightnessFactor") ? 1f : 100f) * by);
    }
}
