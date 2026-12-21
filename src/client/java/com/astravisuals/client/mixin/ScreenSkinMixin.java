package com.astravisuals.client.mixin;

import com.astravisuals.client.gui.GhostSkin;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the Ghost version of the screens around the server list in place of the game's. */
@Mixin(Screen.class)
public class ScreenSkinMixin {

    @Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At("HEAD"), cancellable = true)
    private void astravisuals$skin(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (GhostSkin.render((Screen) (Object) this, ctx, mouseX, mouseY, delta)) ci.cancel();
    }
}
