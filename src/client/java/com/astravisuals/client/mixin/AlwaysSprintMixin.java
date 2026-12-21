package com.astravisuals.client.mixin;

import com.astravisuals.client.module.AlwaysSprint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(KeyboardInput.class)
abstract class AlwaysSprintMixin {
    @ModifyArg(method = "tick", at = @At(value = "INVOKE",
        target = "Lnet/minecraft/world/entity/player/Input;<init>(ZZZZZZZ)V"), index = 6)
    private boolean ghostvisuals$sprint(boolean manual) {
        if (manual || !AlwaysSprint.active()) return manual;
        Minecraft mc = Minecraft.getInstance();
        return mc.gui.screen() == null && mc.player != null && mc.options.keyUp.isDown();
    }
}