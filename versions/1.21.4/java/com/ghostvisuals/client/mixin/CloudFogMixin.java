package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.module.modules.visuals.Sky;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.renderer.CloudRenderer;
import net.minecraft.client.renderer.FogParameters;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The newest game gives clouds a fog of their own; here the fog of the ground would paint them over completely. */
@Mixin(CloudRenderer.class)
public abstract class CloudFogMixin {
    @Unique private FogParameters ghostvisuals$before;

    @Inject(method = "render", at = @At("HEAD"))
    private void ghostvisuals$far(CallbackInfo ci) {
        ghostvisuals$before = null;
        if (!Sky.active()) return;
        FogParameters fog = ghostvisuals$before = RenderSystem.getShaderFog();
        RenderSystem.setShaderFog(new FogParameters(96, 640, fog.shape(), fog.red(), fog.green(), fog.blue(), fog.alpha()));
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void ghostvisuals$back(CallbackInfo ci) {
        if (ghostvisuals$before != null) RenderSystem.setShaderFog(ghostvisuals$before);
    }
}
