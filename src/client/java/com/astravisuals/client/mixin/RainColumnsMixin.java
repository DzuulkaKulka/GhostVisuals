package com.astravisuals.client.mixin;

import com.astravisuals.client.module.modules.visuals.Sky;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.WeatherEffectRenderer;
import net.minecraft.client.renderer.state.level.WeatherRenderState;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Ambience draws its own rain, so the game's rain columns are dropped; snow stays. */
@Mixin(WeatherEffectRenderer.class)
public abstract class RainColumnsMixin {
    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void astravisuals$rain(ClientLevel level, float ticks, Vec3 camera, WeatherRenderState state, CallbackInfo ci) {
        if (Sky.prettyRain()) state.rainColumns.clear();
    }
}
