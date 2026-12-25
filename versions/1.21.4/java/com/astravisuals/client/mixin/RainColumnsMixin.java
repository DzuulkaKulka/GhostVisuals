package com.astravisuals.client.mixin;

import com.astravisuals.client.module.modules.visuals.Sky;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Ambience draws its own rain, so the game's rain columns are dropped; snow stays. */
@Mixin(WeatherEffectRenderer.class)
public abstract class RainColumnsMixin {
    @Inject(method = "collectColumnInstances", at = @At("TAIL"))
    private void astravisuals$rain(Level level, int time, float ticks, Vec3 camera, int radius, List<?> rain, List<?> snow, CallbackInfo ci) {
        if (Sky.prettyRain()) rain.clear();
    }
}
