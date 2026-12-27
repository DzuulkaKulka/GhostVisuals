package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.gui.GhostGridScreen;
import com.ghostvisuals.client.gui.GhostMenuScreen;
import com.ghostvisuals.client.gui.GhostSkin;
import com.ghostvisuals.client.gui.GlassBackdrop;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** In the Ghost menu the background is copied for the glass instead of being blurred. */
@Mixin(GameRenderer.class)
public class MenuGlassMixin {
    @Inject(method = "processBlurEffect", at = @At("HEAD"), cancellable = true)
    private void ghostvisuals$menuGlass(CallbackInfo ci) {
        var screen = Minecraft.getInstance().screen;
        if (!(screen instanceof GhostMenuScreen) && !(screen instanceof GhostGridScreen) 
                && !(screen instanceof com.ghostvisuals.client.gui.OnlineChoiceScreen) && !GhostSkin.skins(screen)) return;
        GlassBackdrop.copyNow();
        ci.cancel();
    }
}
