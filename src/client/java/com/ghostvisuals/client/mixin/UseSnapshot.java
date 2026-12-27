package com.ghostvisuals.client.mixin;
import com.ghostvisuals.client.hud.Timers;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
@Mixin(MultiPlayerGameMode.class)
public class UseSnapshot {
    @Inject(method="useItemOn", at=@At("HEAD"))
    private void ghostvisuals$rememberBlock(net.minecraft.client.player.LocalPlayer player, InteractionHand hand,
            net.minecraft.world.phys.BlockHitResult hit, CallbackInfoReturnable<InteractionResult> ci) {
        Timers.remember(player.getCooldowns(), player.getItemInHand(hand));
    }

    @Inject(method="useItem", at=@At("HEAD"))
    private void ghostvisuals$remember(Player player, InteractionHand hand, CallbackInfoReturnable<InteractionResult> ci) {
        Timers.remember(player.getCooldowns(), player.getItemInHand(hand));
    }
}
