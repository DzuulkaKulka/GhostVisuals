package com.astravisuals.client.mixin;

import com.astravisuals.client.hud.BossBars;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.components.LerpingBossEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.Map;
import java.util.UUID;

@Mixin(BossHealthOverlay.class)
public class BossBarMixin {
    @Shadow @org.spongepowered.asm.mixin.Final
    private Map<UUID, LerpingBossEvent> events;

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void astravisuals$bossBars(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        BossBars.count = events.size();
        if (BossBars.mode == BossBars.HIDE_BARS && !events.isEmpty()) ci.cancel();
    }
}
