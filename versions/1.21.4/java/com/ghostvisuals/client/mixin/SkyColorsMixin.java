package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.module.modules.visuals.Sky;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientLevel.class)
public abstract class SkyColorsMixin {
    @ModifyReturnValue(method = "getSkyColor", at = @At("RETURN"))
    private int ghostvisuals$sky(int original) {
        return Sky.skyColor(original);
    }

    @ModifyReturnValue(method = "getCloudColor", at = @At("RETURN"))
    private int ghostvisuals$clouds(int original) {
        return Sky.cloudColor(original);
    }

    @ModifyReturnValue(method = "getStarBrightness", at = @At("RETURN"))
    private float ghostvisuals$stars(float original) {
        return Sky.starBrightness(original);
    }
}
