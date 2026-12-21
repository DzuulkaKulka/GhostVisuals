package com.astravisuals.client.mixin;

import com.astravisuals.client.module.Freelook;

import net.minecraft.client.MouseHandler;
import net.minecraft.client.player.LocalPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;


@Mixin(MouseHandler.class)
abstract class FreelookTurnMixin {
    @Redirect(method = "turnPlayer(D)V", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
    private void ghostvisuals$freelook(LocalPlayer player, double dy, double dx) {
        if (Freelook.active()) {
            Freelook.turn(dy, dx);
            } else {
            player.turn(dy, dx);
        }
    }
}
