package com.astravisuals.client.mixin;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.astravisuals.client.module.modules.visuals.Sky;
import net.minecraft.client.renderer.SkyRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(SkyRenderer.class)
public abstract class SkyRendererMixin {
    @ModifyVariable(method = "renderSkyDisc", at = @At("HEAD"), argsOnly = true)
    private int astravisuals$disc(int color) {
        return Sky.disc(color);
    }

    @ModifyArg(method = "renderSkyDisc", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/systems/RenderPass;setPipeline(Lcom/mojang/blaze3d/pipeline/RenderPipeline;)V"), index = 0)
    private RenderPipeline astravisuals$sky(RenderPipeline vanilla) {
        return Sky.skyOn() ? Sky.PIPELINE : vanilla;
    }
}
