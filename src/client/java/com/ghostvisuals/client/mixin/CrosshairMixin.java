package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.module.Crosshair;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Swaps only the picture of the crosshair: when it is hidden, and the attack indicator, stay as in the game. */
@Mixin(Hud.class)
abstract class CrosshairMixin {
    @WrapOperation(method = "extractCrosshair", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;blitSprite(Lcom/mojang/blaze3d/pipeline/RenderPipeline;Lnet/minecraft/resources/Identifier;IIII)V"))
    private void ghostvisuals$own(GuiGraphicsExtractor ctx, RenderPipeline pipeline, Identifier sprite,
                                  int x, int y, int w, int h, Operation<Void> original) {
        if (!Crosshair.draw(ctx)) original.call(ctx, pipeline, sprite, x, y, w, h);
    }
}
