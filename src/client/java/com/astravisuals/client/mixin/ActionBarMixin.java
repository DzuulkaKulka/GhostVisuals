package com.astravisuals.client.mixin;

import com.astravisuals.client.hud.Combat;
import net.minecraft.client.gui.Hud;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public class ActionBarMixin {
    /** A combat message in the action bar goes to the island instead. */
    @Inject(method = "setOverlayMessage", at = @At("HEAD"), cancellable = true)
    private void astravisuals$combat(Component message, boolean animate, CallbackInfo ci) {
        if (!Combat.enabled || message == null) return;
        String text = message.getString();
        if (Combat.matches(text)) {
            Combat.seen(text, 2600L);
            ci.cancel();
        } else Combat.over(text);
    }
}
