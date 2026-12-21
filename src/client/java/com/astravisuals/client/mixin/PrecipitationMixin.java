package com.astravisuals.client.mixin;

import com.astravisuals.client.module.modules.visuals.Sky;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Ambience: rain, snow or nothing regardless of the biome. */
@Mixin(ClientLevel.class)
public abstract class PrecipitationMixin {
    @Inject(method = "getPrecipitationAt", at = @At("RETURN"), cancellable = true)
    private void astravisuals$type(BlockPos pos, CallbackInfoReturnable<Biome.Precipitation> cir) {
        cir.setReturnValue(Sky.precipitation(cir.getReturnValue()));
    }
}
