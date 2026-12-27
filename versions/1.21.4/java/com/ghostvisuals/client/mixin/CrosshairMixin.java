package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.module.Crosshair;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.Function;

/** Swaps only the picture of the crosshair: when it is hidden, and the attack indicator, stay as in the game. */
@Mixin(Gui.class)
abstract class CrosshairMixin {
    @WrapOperation(method = "renderCrosshair", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/gui/GuiGraphics;blitSprite(Ljava/util/function/Function;Lnet/minecraft/resources/ResourceLocation;IIII)V"))
    private void ghostvisuals$own(GuiGraphics ctx, Function<ResourceLocation, RenderType> type, ResourceLocation sprite,
                                  int x, int y, int w, int h, Operation<Void> original) {
        if (!Crosshair.draw(ctx)) original.call(ctx, type, sprite, x, y, w, h);
    }
}
