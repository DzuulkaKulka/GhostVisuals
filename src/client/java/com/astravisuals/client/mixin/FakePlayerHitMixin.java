package com.astravisuals.client.mixin;

import com.astravisuals.client.module.modules.player.FakePlayer;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The server does not know the dummy, so clicks on it must never leave the client. */
@Mixin(MultiPlayerGameMode.class)
public class FakePlayerHitMixin {
    @Inject(method = "attack", at = @At("HEAD"), cancellable = true)
    private void ghostvisuals$attack(Player player, Entity target, CallbackInfo ci) {
        if (FakePlayer.isDummy(target)) {
            FakePlayer.hit(target);
            ci.cancel();
        }
    }

    @Inject(method = "interact", at = @At("HEAD"), cancellable = true)
    //#if 26.2
    private void ghostvisuals$interact(Player player, Entity target, EntityHitResult hit, InteractionHand hand,
                                       CallbackInfoReturnable<InteractionResult> cir) {
    //#else
    //$ private void ghostvisuals$interact(Player player, Entity target, InteractionHand hand,
    //$                                    CallbackInfoReturnable<InteractionResult> cir) {
    //#endif
        if (FakePlayer.isDummy(target)) cir.setReturnValue(InteractionResult.PASS);
    }
    //#if 1.21.11 1.21.4
    //$
    //$ @Inject(method = "interactAt", at = @At("HEAD"), cancellable = true)
    //$ private void ghostvisuals$interactAt(Player player, Entity target, EntityHitResult hit, InteractionHand hand,
    //$                                      CallbackInfoReturnable<InteractionResult> cir) {
    //$     if (FakePlayer.isDummy(target)) cir.setReturnValue(InteractionResult.PASS);
    //$ }
    //#endif
}
