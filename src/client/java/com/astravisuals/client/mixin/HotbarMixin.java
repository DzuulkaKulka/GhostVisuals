package com.astravisuals.client.mixin;

import com.astravisuals.client.hud.HudManager;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Hides the vanilla item slots while the Hotbar HUD element replaces them, and carries hearts, armour, food,
 * experience and the item name along so they always sit just above the glass hotbar.
 */
@Mixin(Hud.class)
public class HotbarMixin {
    @Unique private boolean astravisuals$moved;

    @Inject(method = "extractHotbarAndDecorations", at = @At("HEAD"))
    private void astravisuals$follow(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) {
        float[] at = HudManager.hotbarAnchor();
        astravisuals$moved = at != null;
        if (at == null) return;
        var pose = graphics.pose();
        pose.pushMatrix();
        pose.translate(at[0], at[1]);
        pose.scale(at[2], at[2]);
        // the point vanilla builds from: screen middle, bottom edge of the experience bar
        pose.translate(-graphics.guiWidth() / 2, -(graphics.guiHeight() - 24));
    }

    @Inject(method = "extractHotbarAndDecorations", at = @At("RETURN"))
    private void astravisuals$restore(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) {
        if (astravisuals$moved) graphics.pose().popMatrix();
        astravisuals$moved = false;
    }

    @Inject(method = "extractItemHotbar", at = @At("HEAD"), cancellable = true)
    private void astravisuals$hotbar(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) {
        if (HudManager.replacesHotbar()) ci.cancel();
    }
}
