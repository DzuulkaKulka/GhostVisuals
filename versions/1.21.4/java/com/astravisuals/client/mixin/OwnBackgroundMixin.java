package com.astravisuals.client.mixin;

import com.astravisuals.compat.EventScreen;
import com.astravisuals.compat.Gui2d;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The newest game draws the background of a screen before anything else; this one only when the screen draws its buttons. */
@Mixin(Screen.class)
public class OwnBackgroundMixin {
    @Inject(method = "renderWithTooltip", at = @At("HEAD"))
    private void astravisuals$background(GuiGraphics ctx, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (!((Object) this instanceof EventScreen screen)) return;
        Gui2d.nextStratum(ctx);
        screen.renderBackground(ctx, mouseX, mouseY, delta);
        Gui2d.nextStratum(ctx);
    }
}
