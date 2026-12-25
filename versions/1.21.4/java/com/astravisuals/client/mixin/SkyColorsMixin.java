package com.astravisuals.client.mixin;

import com.astravisuals.client.module.modules.visuals.Sky;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.multiplayer.ClientLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ClientLevel.class)
public abstract class SkyColorsMixin {
    @ModifyReturnValue(method = "getSkyColor", at = @At("RETURN"))
    private int astravisuals$sky(int original) {
        return Sky.skyColor(original);
    }

    @ModifyReturnValue(method = "getCloudColor", at = @At("RETURN"))
    private int astravisuals$clouds(int original) {
        return Sky.cloudColor(original);
    }

    @ModifyReturnValue(method = "getStarBrightness", at = @At("RETURN"))
    private float astravisuals$stars(float original) {
        return Sky.starBrightness(original);
    }
}
