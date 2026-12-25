package com.astravisuals.client.mixin;

import com.astravisuals.client.module.modules.visuals.Sky;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Ambience: rain, snow or nothing regardless of the biome. */
@Mixin(WeatherEffectRenderer.class)
public abstract class PrecipitationMixin {
    @Inject(method = "getPrecipitationAt", at = @At("RETURN"), cancellable = true)
    private void astravisuals$type(Level level, BlockPos pos, CallbackInfoReturnable<Biome.Precipitation> cir) {
        cir.setReturnValue(Sky.precipitation(cir.getReturnValue()));
    }
}
