package com.astravisuals.client.mixin;

import com.astravisuals.client.module.modules.visuals.Sky;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.SkyRenderer;
import org.joml.Vector4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SkyRenderer.class)
public abstract class StarColorMixin {
    @WrapOperation(method = "renderStars", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lcom/mojang/blaze3d/systems/RenderSystem;setShaderColor(FFFF)V"))
    private void astravisuals$stars(float red, float green, float blue, float alpha, Operation<Void> original) {
        Vector4f color = Sky.starColor(new Vector4f(red, green, blue, alpha));
        original.call(color.x, color.y, color.z, color.w);
    }
}
