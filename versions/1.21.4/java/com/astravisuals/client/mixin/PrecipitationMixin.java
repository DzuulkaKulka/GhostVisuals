package com.astravisuals.client.mixin;

import com.astravisuals.client.module.modules.visuals.Sky;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Ambience: rain, snow or nothing regardless of the biome. */
@Mixin(WeatherEffectRenderer.class)
public abstract class PrecipitationMixin {
    @ModifyReturnValue(method = "getPrecipitationAt", at = @At("RETURN"))
    private Biome.Precipitation astravisuals$type(Biome.Precipitation original) {
        return Sky.precipitation(original);
    }
}
