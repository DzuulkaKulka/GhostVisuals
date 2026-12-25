package com.astravisuals.client.mixin;

import com.astravisuals.client.online.GhostOnline;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The ghost by the name above a player's head. */
@Mixin(EntityRenderer.class)
public class BadgeNameTagMixin {
    @Inject(method = "getNameTag", at = @At("RETURN"), cancellable = true)
    private void ghostvisuals$badge(Entity entity, CallbackInfoReturnable<Component> cir) {
        if (entity instanceof Player) cir.setReturnValue(GhostOnline.badge(cir.getReturnValue(), entity.getUUID()));
    }
}
