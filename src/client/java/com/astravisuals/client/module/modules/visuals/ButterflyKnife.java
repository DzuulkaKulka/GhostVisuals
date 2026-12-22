package com.astravisuals.client.module.modules.visuals;

import com.astravisuals.client.knife.ButterflyModule;
import com.astravisuals.client.knife.KnifeStyle;
import com.astravisuals.client.module.Category;
import com.astravisuals.client.module.Module;
import com.astravisuals.client.module.ModuleManager;
import com.astravisuals.client.module.setting.KeySetting;
import com.astravisuals.client.module.setting.ModeSetting;
import com.astravisuals.client.module.setting.NumberSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

/** Every sword in your hand looks and moves like a butterfly knife. Only the looks change. */
public class ButterflyKnife extends Module {
    /** In the order of {@link KnifeStyle#values()}; the chosen one is saved like any other setting. */
    private static final String[] STYLES = {"Zwykły", "Fade", "Ruby", "Sapphire", "Emerald", "Black Pearl",
            "Biały", "Fioletowy", "Różowy", "Czarny", "Złoty"};

    private final ModeSetting style;
    private final NumberSetting volume;
    private final KeySetting inspect;
    private final KeySetting closeOpen;
    private boolean inspectDown;
    private boolean closeDown;

    public ButterflyKnife() {
        super("Butterfly Knife", "Your sword looks and moves like a butterfly knife", Category.VISUALS);
        style = add(new ModeSetting("Styl", STYLES, 0));
        volume = add(new NumberSetting("Głośność", 1f, 0f, 1f, 0.05f));
        inspect = add(new KeySetting("Oglądanie noża", GLFW.GLFW_KEY_R));
        closeOpen = add(new KeySetting("Zamknij / otwórz", GLFW.GLFW_KEY_G));
    }

    @Override
    protected void onEnable() {
        ButterflyModule.setEnabled(true);
    }

    @Override
    protected void onDisable() {
        ButterflyModule.setEnabled(false);
    }

    /** Runs every client tick: each key acts once when it goes down, never while a screen (chat, menu) is open. */
    public static void pollKeys(Minecraft client) {
        for (Module module : ModuleManager.getInstance().getModules()) {
            if (module instanceof ButterflyKnife knife) knife.poll(client);
        }
    }

    private void poll(Minecraft client) {
        // also while the module is off, so a loaded config is already in place when it is turned on
        ButterflyModule.setStyle(KnifeStyle.values()[style.getIndex()]);
        ButterflyModule.setSoundVolume(volume.get());
        boolean ready = isEnabled() && client.player != null && client.gui.screen() == null;
        boolean inspectNow = isDown(client, inspect);
        boolean closeNow = isDown(client, closeOpen);
        if (ready && inspectNow && !inspectDown) ButterflyModule.inspect();
        if (ready && closeNow && !closeDown) ButterflyModule.toggleClosed();
        inspectDown = inspectNow;
        closeDown = closeNow;
    }

    private static boolean isDown(Minecraft client, KeySetting setting) {
        return setting.get() > 0 && InputConstants.isKeyDown(client.getWindow(), setting.get());
    }
}
