package com.astravisuals.client.mixin;

import com.astravisuals.client.gui.GhostMenuScreen;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(Gui.class)
public class TitleSwapMixin {

    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true)
    private Screen astravisuals$menu(Screen screen) {
        return GhostMenuScreen.swap(screen);
    }
}
