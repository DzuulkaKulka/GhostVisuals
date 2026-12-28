package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.gui.WindowBrand;
import com.mojang.blaze3d.platform.Window;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Window.class)
public class WindowIconMixin {

    /** As early as possible: the taskbar button is there before the game sets its own icon. */
    @Inject(method = "<init>", at = @At("RETURN"))
    private void ghostvisuals$brandEarly(CallbackInfo ci) {
        WindowBrand.apply(((Window) (Object) this).handle());
    }

    @Inject(method = "setMode", at = @At("RETURN"))
    private void ghostvisuals$modeChanged(CallbackInfo ci) {
        WindowBrand.modeChanged();
    }

    @Inject(method = "setIcon", at = @At("RETURN"))
    private void ghostvisuals$brand(CallbackInfo ci) {
        WindowBrand.apply(((Window) (Object) this).handle());
    }
}
