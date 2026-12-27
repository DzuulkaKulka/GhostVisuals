package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.gui.GhostMenuScreen;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Gui.class)
public class TitleSwapMixin {

    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen ghostvisuals$menu(Screen screen) {
        return GhostMenuScreen.swap(screen);
    }
}
