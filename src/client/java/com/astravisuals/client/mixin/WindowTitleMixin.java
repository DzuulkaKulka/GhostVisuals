package com.astravisuals.client.mixin;

import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Minecraft.class)
public class WindowTitleMixin {

    @Inject(method = "createTitle", at = @At("HEAD"), cancellable = true)
    private void astravisuals$title(CallbackInfoReturnable<String> cir) {
        cir.setReturnValue("GhostVisuals " + SharedConstants.getCurrentVersion().name());
    }
}
