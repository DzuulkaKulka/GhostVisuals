package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.module.modules.visuals.Sky;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class NoCloudsMixin {
    @Inject(method = "addCloudsPass", at = @At("HEAD"), cancellable = true)
    private void ghostvisuals$none(CallbackInfo ci) {
        if (Sky.noClouds()) ci.cancel();
    }
}
