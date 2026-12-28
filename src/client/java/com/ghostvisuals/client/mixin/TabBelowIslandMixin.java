package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.hud.HudManager;
import com.ghostvisuals.client.hud.TabPlace;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Moves the whole player list under the island, so neither covers the other. */
@Mixin(PlayerTabOverlay.class)
public class TabBelowIslandMixin {
    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void ghostvisuals$below(GuiGraphicsExtractor graphics, int width, Scoreboard scoreboard, Objective objective, CallbackInfo ci) {
        TabPlace.begin(HudManager.get().island(), width, graphics.guiHeight());
        var pose = graphics.pose();
        pose.pushMatrix();
        if (TabPlace.shift() > 0f || TabPlace.scale() < 1f) {
            pose.translate(width / 2f, TabPlace.TOP + TabPlace.shift());
            pose.scale(TabPlace.scale(), TabPlace.scale());
            pose.translate(-width / 2f, -TabPlace.TOP);
        }
    }

    /** The backgrounds of the header, the names and the footer tell how big the list is. */
    @ModifyArg(method = "extractRenderState", index = 3, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/GuiGraphicsExtractor;fill(IIIII)V"))
    private int ghostvisuals$size(int x0, int y0, int x1, int y1, int color) {
        TabPlace.part(x0, x1, y1);
        return y1;
    }

    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void ghostvisuals$done(GuiGraphicsExtractor graphics, int width, Scoreboard scoreboard, Objective objective, CallbackInfo ci) {
        graphics.pose().popMatrix();
        TabPlace.end();
    }
}
