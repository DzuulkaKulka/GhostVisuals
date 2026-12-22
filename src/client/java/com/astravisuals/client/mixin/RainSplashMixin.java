package com.astravisuals.client.mixin;

import com.astravisuals.client.module.modules.visuals.Sky;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/** With Ambience's rain the rings replace the game's blue splash squares; lava and campfires still smoke. */
@Mixin(ClientLevel.class)
public abstract class RainSplashMixin {
    @Redirect(method = "tickWeatherEffects", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/ClientLevel;addParticle(Lnet/minecraft/core/particles/ParticleOptions;DDDDDD)V"))
    private void astravisuals$splash(ClientLevel level, ParticleOptions particle, double x, double y, double z, double dx, double dy, double dz) {
        if (particle != ParticleTypes.RAIN || !Sky.prettyRain()) level.addParticle(particle, x, y, z, dx, dy, dz);
    }
}
