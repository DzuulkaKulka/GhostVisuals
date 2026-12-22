package com.astravisuals.client.mixin;

import com.astravisuals.client.hud.BossBars;
import com.astravisuals.client.hud.Combat;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.components.LerpingBossEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

@Mixin(BossHealthOverlay.class)
public class BossBarMixin {
    @Shadow @org.spongepowered.asm.mixin.Final
    private Map<UUID, LerpingBossEvent> events;

    /** Combat boss bars, taken out of the map while the vanilla overlay draws. */
    @Unique
    private final Map<UUID, LerpingBossEvent> astravisuals$stash = new HashMap<>();

    @Unique
    private final Map<UUID, String> astravisuals$previous = new HashMap<>();

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void astravisuals$bossBars(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        astravisuals$stash.clear();
        if (!Combat.enabled) astravisuals$previous.clear();
        else {
            boolean combatBar = false;
            if (!astravisuals$previous.isEmpty()) astravisuals$previous.keySet().retainAll(events.keySet());
            Iterator<Map.Entry<UUID, LerpingBossEvent>> it = events.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, LerpingBossEvent> e = it.next();
                String name = e.getValue().getName().getString();
                if (Combat.matches(name)) {
                    combatBar = true;
                    if (!name.equals(astravisuals$previous.put(e.getKey(), name)) || Combat.secondsLeft() < 0)
                        Combat.seenBar(name, 400L);
                    astravisuals$stash.put(e.getKey(), e.getValue());
                    it.remove();
                } else astravisuals$previous.remove(e.getKey());
            }
            if (!combatBar) Combat.barGone();
        }
        BossBars.count = events.size();
        if (BossBars.mode == BossBars.HIDE_BARS && !events.isEmpty()) {
            events.putAll(astravisuals$stash);
            astravisuals$stash.clear();
            ci.cancel();
        }
    }

    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void astravisuals$restore(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (!astravisuals$stash.isEmpty()) {
            events.putAll(astravisuals$stash);
            astravisuals$stash.clear();
        }
    }
}
