package com.astravisuals.client.mixin;

import com.astravisuals.client.cosmetics.Cosmetics;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Same skin for your own face in the player list. */
@Mixin(PlayerInfo.class)
public class TabSkinMixin {
    @Inject(method = "getSkin", at = @At("RETURN"), cancellable = true)
    private void ghostvisuals$skin(CallbackInfoReturnable<PlayerSkin> cir) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.player.getUUID().equals(((PlayerInfo) (Object) this).getProfile().id())) {
            cir.setReturnValue(Cosmetics.apply(cir.getReturnValue()));
        }
    }
}
