package com.astravisuals.client.mixin;

import com.astravisuals.client.module.modules.visuals.Sky;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** The custom sky has its own horizon, so the game's red glow stays away. */
@Mixin(DimensionSpecialEffects.OverworldEffects.class)
public abstract class SunriseMixin {
    @ModifyReturnValue(method = "isSunriseOrSunset", at = @At("RETURN"))
    private boolean astravisuals$glow(boolean original) {
        return original && !Sky.skyOn();
    }
}
