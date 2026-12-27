package com.astravisuals.client.mixin;

import com.astravisuals.client.module.modules.visuals.Sky;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FogRenderer.class)
public abstract class FogMixin {
    /** Ambience fog strength. Scales the final fog distances, so it also works when the world fog is hidden by render distance. */
    @Inject(method = "setupFog", at = @At("RETURN"))
    private void astravisuals$fog(Camera camera, int renderDistance, DeltaTracker tracker, float partial,
                                  ClientLevel level, CallbackInfoReturnable<FogData> cir) {
        FogData d = cir.getReturnValue();
        if (d == null) return;
        Sky.scaleFog(d);
        d.color = Sky.fogColor(d.color);
    }
}
