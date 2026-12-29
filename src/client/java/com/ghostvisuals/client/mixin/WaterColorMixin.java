package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.module.modules.visuals.WaterColor;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Ambience: every biome gives the picked colour, so lakes and seas have no patches. */
@Mixin(Biome.class)
public abstract class WaterColorMixin {
    @ModifyReturnValue(method = "getWaterColor", at = @At("RETURN"))
    private int ghostvisuals$water(int original) {
        return WaterColor.of(original);
    }
}
