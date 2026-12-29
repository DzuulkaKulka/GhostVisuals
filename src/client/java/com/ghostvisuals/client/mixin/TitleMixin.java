package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.hud.HudManager;
import com.ghostvisuals.client.hud.TitleHud;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lets the Title HUD element draw the title and subtitle in place of the game. */
@Mixin(Hud.class)
public class TitleMixin implements TitleHud.Source {
    @Shadow private int titleTime;
    @Shadow private Component title;
    @Shadow private Component subtitle;
    @Shadow private int titleFadeInTime;
    @Shadow private int titleStayTime;
    @Shadow private int titleFadeOutTime;

    @Inject(method = "extractTitle", at = @At("HEAD"), cancellable = true)
    private void ghostvisuals$drawTitle(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) {
        if (HudManager.replacesTitle()) ci.cancel();
    }

    @Override
    public Component ghostvisuals$title() {
        return titleTime > 0 ? title : null;
    }

    @Override
    public Component ghostvisuals$subtitle() {
        return subtitle;
    }

    @Override
    public float ghostvisuals$titleAlpha(float partial) {
        float left = titleTime - partial;
        if (titleTime > titleFadeOutTime + titleStayTime) {
            float passed = titleFadeInTime + titleStayTime + titleFadeOutTime - left;
            return Math.clamp(passed / Math.max(1, titleFadeInTime), 0f, 1f);
        }
        return titleTime <= titleFadeOutTime ? Math.clamp(left / Math.max(1, titleFadeOutTime), 0f, 1f) : 1f;
    }
}
