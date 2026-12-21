package com.astravisuals.client.mixin;

import com.astravisuals.client.hud.ClickRate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class ClickRateMixin {
    @Inject(method = "onButton", at = @At("HEAD"))
    private void ghostvisuals$count(long window, MouseButtonInfo info, int action, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (window != mc.getWindow().handle() || (action != GLFW.GLFW_PRESS && action != GLFW.GLFW_RELEASE)) return;
        ClickRate rate = switch (info.button()) {
            case GLFW.GLFW_MOUSE_BUTTON_LEFT -> ClickRate.LEFT;
            case GLFW.GLFW_MOUSE_BUTTON_RIGHT -> ClickRate.RIGHT;
            default -> null;
        };
        if (rate != null) rate.event(action == GLFW.GLFW_PRESS,
            mc.player != null && mc.gui.screen() == null && mc.isWindowActive(), System.nanoTime());
    }
}