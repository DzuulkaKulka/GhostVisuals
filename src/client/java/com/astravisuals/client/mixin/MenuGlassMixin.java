package com.astravisuals.client.mixin;

import com.astravisuals.client.gui.GhostMenuScreen;
import com.astravisuals.client.gui.GlassBackdrop;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** In the Ghost menu the split point of the GUI pass copies the background for the glass instead of blurring it. */
@Mixin(GuiRenderer.class)
public class MenuGlassMixin {

    @WrapOperation(method = "draw", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;processBlurEffect()V"))
    private void astravisuals$menuGlass(GameRenderer renderer, Operation<Void> original) {
        if (Minecraft.getInstance().gui.screen() instanceof GhostMenuScreen
                || Minecraft.getInstance().gui.screen() instanceof com.astravisuals.client.gui.OnlineChoiceScreen
                || Minecraft.getInstance().gui.screen() instanceof com.astravisuals.client.gui.GhostGridScreen
                || com.astravisuals.client.gui.GhostSkin.skins(Minecraft.getInstance().gui.screen())) GlassBackdrop.copyNow();
        else original.call(renderer);
    }
}
