package com.astravisuals.client.mixin;

import com.astravisuals.client.hud.HudManager;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.world.scores.Objective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hides the vanilla sidebar while the Scoreboard HUD element replaces it. */
@Mixin(Hud.class)
public class ScoreboardMixin {
    @Inject(method = "displayScoreboardSidebar", at = @At("HEAD"), cancellable = true)
    private void astravisuals$sidebar(GuiGraphicsExtractor graphics, Objective objective, CallbackInfo ci) {
        if (HudManager.replacesScoreboard()) ci.cancel();
    }
}
