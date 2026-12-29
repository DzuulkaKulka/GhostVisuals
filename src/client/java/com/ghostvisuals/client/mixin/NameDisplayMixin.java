package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.module.modules.player.NameChanger;
import net.minecraft.world.entity.Display;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Floating texts keep their lines; after the nick changes they have to be split again. */
@Mixin(Display.TextDisplay.class)
public class NameDisplayMixin {
    @Shadow private Display.TextDisplay.CachedInfo clientDisplayCache;
    @Unique private int ghostvisuals$nick;

    @Inject(method = "cacheDisplay", at = @At("HEAD"))
    private void ghostvisuals$refresh(CallbackInfoReturnable<?> info) {
        int now = NameChanger.version();
        if (now == ghostvisuals$nick) return;
        ghostvisuals$nick = now;
        clientDisplayCache = null;
    }
}
