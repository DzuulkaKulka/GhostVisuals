package com.astravisuals.client.mixin;

import com.astravisuals.client.gui.WindowBrand;
import com.mojang.blaze3d.platform.Window;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Window.class)
public class WindowIconMixin {

    @Inject(method = "setIcon", at = @At("RETURN"))
    private void astravisuals$brand(CallbackInfo ci) {
        WindowBrand.apply(((Window) (Object) this).handle());
    }
}
