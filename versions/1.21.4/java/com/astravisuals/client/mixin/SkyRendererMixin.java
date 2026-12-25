package com.astravisuals.client.mixin;

import com.astravisuals.client.module.modules.visuals.Sky;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SkyRenderer.class)
public abstract class SkyRendererMixin {
    @Shadow @Final private VertexBuffer topSkyBuffer;

    @Inject(method = "renderSkyDisc", at = @At("HEAD"), cancellable = true)
    private void astravisuals$disc(float red, float green, float blue, CallbackInfo ci) {
        ResourceLocation photo = Sky.photo();
        if (photo == null) return;
        int color = Sky.disc(0);
        RenderSystem.setShaderColor((color >> 16 & 255) / 255f, (color >> 8 & 255) / 255f, (color & 255) / 255f, (color >>> 24) / 255f);
        topSkyBuffer.bind();
        Sky.PIPELINE.run("Sampler0", Minecraft.getInstance().getTextureManager().getTexture(photo).getId(), topSkyBuffer::draw);
        VertexBuffer.unbind();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        ci.cancel();
    }

    @Inject(method = {"renderSun", "renderMoon"}, at = @At("HEAD"), cancellable = true)
    private void astravisuals$sunless(CallbackInfo ci) {
        if (Sky.hidesSun()) ci.cancel();
    }
}
