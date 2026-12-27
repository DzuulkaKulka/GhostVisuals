package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.module.Zoom;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class ZoomScrollMixin {
    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void ghostvisuals$zoom(long handle, double x, double y, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (handle == mc.getWindow().handle() && mc.player != null && mc.gui.screen() == null && mc.gui.overlay() == null
                && Zoom.scrolled(y)) ci.cancel();
    }
}
