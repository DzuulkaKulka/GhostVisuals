package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.gui.Theme;
import com.ghostvisuals.client.hud.BossBars;
import com.ghostvisuals.client.hud.Combat;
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
    private final Map<UUID, LerpingBossEvent> ghostvisuals$stash = new HashMap<>();

    @Unique
    private final Map<UUID, String> ghostvisuals$previous = new HashMap<>();

    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void ghostvisuals$bossBars(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        ghostvisuals$stash.clear();
        if (!Combat.enabled) ghostvisuals$previous.clear();
        else {
            boolean combatBar = false;
            if (!ghostvisuals$previous.isEmpty()) ghostvisuals$previous.keySet().retainAll(events.keySet());
            Iterator<Map.Entry<UUID, LerpingBossEvent>> it = events.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, LerpingBossEvent> e = it.next();
                String name = e.getValue().getName().getString();
                if (Combat.matches(name)) {
                    combatBar = true;
                    if (!name.equals(ghostvisuals$previous.put(e.getKey(), name)) || Combat.secondsLeft() < 0)
                        Combat.seenBar(name, 400L);
                    ghostvisuals$stash.put(e.getKey(), e.getValue());
                    it.remove();
                } else ghostvisuals$previous.remove(e.getKey());
            }
            if (!combatBar) Combat.barGone();
        }
        // turned off with ",ghostvisuals bossbar off": the island also acts as if there were none
        boolean off = !Theme.bossBars();
        BossBars.count = off ? 0 : events.size();
        if (off || BossBars.mode == BossBars.HIDE_BARS && !events.isEmpty()) {
            events.putAll(ghostvisuals$stash);
            ghostvisuals$stash.clear();
            ci.cancel();
        }
    }

    @Inject(method = "extractRenderState", at = @At("RETURN"))
    private void ghostvisuals$restore(GuiGraphicsExtractor graphics, CallbackInfo ci) {
        if (!ghostvisuals$stash.isEmpty()) {
            events.putAll(ghostvisuals$stash);
            ghostvisuals$stash.clear();
        }
    }
}
