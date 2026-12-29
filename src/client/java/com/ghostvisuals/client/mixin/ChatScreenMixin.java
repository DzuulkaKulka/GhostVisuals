package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.hud.ViewModelGizmo;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Hides the messages and the input line while the item in hand is being adjusted. The typed text stays. */
@Mixin(ChatScreen.class)
public class ChatScreenMixin {
    @Inject(method = "extractRenderState", at = @At("HEAD"), cancellable = true)
    private void ghostvisuals$clear(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if (ViewModelGizmo.hidesChat()) ci.cancel();
    }
}
