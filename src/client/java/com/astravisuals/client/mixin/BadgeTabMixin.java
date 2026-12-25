package com.astravisuals.client.mixin;

import com.astravisuals.client.online.GhostOnline;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The ghost by the name in the player list. */
@Mixin(PlayerTabOverlay.class)
public class BadgeTabMixin {
    @Inject(method = "getNameForDisplay", at = @At("RETURN"), cancellable = true)
    private void ghostvisuals$badge(PlayerInfo info, CallbackInfoReturnable<Component> cir) {
        cir.setReturnValue(GhostOnline.badge(cir.getReturnValue(), info.getProfile().id()));
    }
}
