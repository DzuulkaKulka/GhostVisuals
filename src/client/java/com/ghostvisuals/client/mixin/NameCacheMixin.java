package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.module.modules.player.NameChanger;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.MutableComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The game keeps text ready to draw; after the nick changes it has to be made again. */
@Mixin(MutableComponent.class)
public class NameCacheMixin {
    @Shadow private Language decomposedWith;
    @Unique private int ghostvisuals$nick;

    @Inject(method = "getVisualOrderText", at = @At("HEAD"))
    private void ghostvisuals$refresh(CallbackInfoReturnable<?> info) {
        int now = NameChanger.version();
        if (now == ghostvisuals$nick) return;
        ghostvisuals$nick = now;
        decomposedWith = null;
    }
}
