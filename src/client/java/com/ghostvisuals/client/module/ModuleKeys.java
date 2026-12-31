package com.ghostvisuals.client.module;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.IntPredicate;

/** Module keys. Every module tracks its own key, so several modules can share one. */
public final class ModuleKeys {
    /** A key that is down; {@code used} is false when it went down inside a menu and so did nothing. */
    private record Held(int key, boolean used) {}

    private static final Map<Module, Held> held = new IdentityHashMap<>();

    private ModuleKeys() {}

    public static void tick(Minecraft client) {
        var window = client.getWindow();
        boolean focused = window != null && GLFW.glfwGetWindowAttrib(window.handle(), GLFW.GLFW_FOCUSED) == 1;
        update(focused, client.gui.screen() == null && client.player != null,
                key -> InputConstants.isKeyDown(window, key));
    }

    static void update(boolean focused, boolean playing, IntPredicate down) {
        for (Module module : ModuleManager.getInstance().getModules()) {
            int key = module.getKey();
            Held was = held.get(module);
            if (was != null && was.key != key) { // the key was changed while it was down
                release(module, was);
                was = null;
            }
            if (!focused) {
                // Alt-tab / lost focus: release hold modules and forget keys, so nothing fires on return.
                // Keys act the moment they go down, so an Alt that turned out to be Alt+Tab is undone here.
                if (was != null && !release(module, was) && was.used
                        && (key == GLFW.GLFW_KEY_LEFT_ALT || key == GLFW.GLFW_KEY_RIGHT_ALT)) module.toggle();
                continue;
            }
            boolean isDown = key > 0 && down.test(key);
            if (!isDown) {
                if (was != null) release(module, was);
            } else if (!playing) {
                // typed in the chat or a menu: remember it, so it does not count as a press after closing
                if (was != null) release(module, was);
                held.put(module, new Held(key, false));
            } else if (was == null) {
                if (module.getBindMode() == Module.BindMode.HOLD) module.setEnabled(true);
                else module.toggle();
                held.put(module, new Held(key, true));
            }
        }
    }

    /** True while a hold module is on only because its key is down. */
    public static boolean holding(Module module) {
        Held now = held.get(module);
        return now != null && now.used && module.getBindMode() == Module.BindMode.HOLD;
    }

    /** Forgets the key; true when that switched a hold module off. */
    private static boolean release(Module module, Held was) {
        held.remove(module);
        if (!was.used || module.getBindMode() != Module.BindMode.HOLD) return false;
        module.setEnabled(false);
        return true;
    }
}
