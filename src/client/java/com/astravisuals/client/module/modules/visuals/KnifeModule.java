package com.astravisuals.client.module.modules.visuals;

import com.astravisuals.client.karambit.SzponModule;
import com.astravisuals.client.knife.ButterflyModule;
import com.astravisuals.client.module.Category;
import com.astravisuals.client.module.Module;
import com.astravisuals.client.module.ModuleManager;
import com.astravisuals.client.module.setting.KeySetting;
import com.astravisuals.client.module.setting.ModeSetting;
import com.astravisuals.client.module.setting.NumberSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Every sword in your hand looks and moves like a karambit or a butterfly knife. Only the looks change. */
public class KnifeModule extends Module {
    /** In the order of the KnifeStyle values of both knives; the chosen one is saved like any other setting. */
    private static final String[] STYLES = {"Zwykły", "Fade", "Ruby", "Sapphire", "Emerald", "Black Pearl",
            "Biały", "Fioletowy", "Różowy", "Czarny", "Złoty"};
    private static final int KARAMBIT = 0;
    private static final int BUTTERFLY = 1;

    private final ModeSetting knife;
    private final ModeSetting style;
    private final NumberSetting volume;
    private final KeySetting inspect;
    private final KeySetting cancel;
    private final KeySetting closeOpen;
    private final KeySetting nextStyle;
    private boolean inspectDown;
    private boolean cancelDown;
    private boolean closeDown;
    private boolean styleDown;

    public KnifeModule() {
        super("KnifeChanger", "Your sword looks and moves like a karambit or a butterfly knife", Category.VISUALS);
        knife = add(new ModeSetting("Nóż", new String[] {"Karambit", "Butterfly"}, KARAMBIT));
        style = add(new ModeSetting("Styl", STYLES, 0));
        volume = add(new NumberSetting("Głośność", 1f, 0f, 1f, 0.05f));
        inspect = add(new KeySetting("Oglądanie noża", GLFW.GLFW_KEY_V));
        cancel = add(new KeySetting("Anuluj animację", GLFW.GLFW_KEY_R));
        closeOpen = add(new KeySetting("Zamknij / otwórz", GLFW.GLFW_KEY_G).showWhen(() -> knife.getIndex() == BUTTERFLY));
        nextStyle = add(new KeySetting("Następny styl", GLFW.GLFW_KEY_UNKNOWN));
    }

    /** The licence of the karambit model asks for this line. */
    @Override
    public String getCredit() {
        return "Karambit: model Yukio (Sketchfab), CC BY 4.0, zmieniony";
    }

    /**
     * Carries over a config saved by the old "Butterfly Knife" module: the knife stays a butterfly, and an inspect key
     * that is still the old default R moves to V, because R now cancels. Keys the player chose stay.
     */
    public void migrateButterflyConfig() {
        knife.setIndex(BUTTERFLY);
        if (inspect.get() == GLFW.GLFW_KEY_R) inspect.set(GLFW.GLFW_KEY_V);
    }

    @Override
    protected void onEnable() {
        apply();
    }

    @Override
    protected void onDisable() {
        apply();
    }

    private boolean karambit() {
        return knife.getIndex() == KARAMBIT;
    }

    private void apply() {
        ButterflyModule.setEnabled(isEnabled() && !karambit());
        SzponModule.setEnabled(isEnabled() && karambit());
        ButterflyModule.setStyle(com.astravisuals.client.knife.KnifeStyle.values()[style.getIndex()]);
        SzponModule.setStyle(com.astravisuals.client.karambit.KnifeStyle.values()[style.getIndex()]);
        ButterflyModule.setSoundVolume(volume.get());
        SzponModule.setSoundVolume(volume.get());
    }

    /** Runs every client tick: each key acts once when it goes down, never while a screen (chat, menu) is open. */
    public static void pollKeys(Minecraft client) {
        for (Module module : ModuleManager.getInstance().getModules()) {
            if (module instanceof KnifeModule knifeModule) knifeModule.poll(client);
        }
    }

    private void poll(Minecraft client) {
        // also while the module is off, so a loaded config is already in place when it is turned on
        apply();
        boolean ready = isEnabled() && client.player != null && client.gui.screen() == null;
        boolean cancelNow = isDown(client, cancel);
        boolean inspectNow = isDown(client, inspect);
        boolean closeNow = isDown(client, closeOpen);
        boolean styleNow = isDown(client, nextStyle);
        // cancel goes first: with both on one key it must not start again what was just stopped
        boolean cancelled = ready && cancelNow && !cancelDown && (karambit() ? SzponModule.cancel() : ButterflyModule.cancel());
        if (ready && inspectNow && !inspectDown && !(cancelled && inspect.get() == cancel.get())) {
            if (karambit()) SzponModule.inspect();
            else ButterflyModule.inspect();
        }
        if (ready && closeNow && !closeDown && !karambit()) ButterflyModule.toggleClosed();
        if (ready && styleNow && !styleDown) {
            style.setIndex((style.getIndex() + 1) % STYLES.length);
            apply();
            client.player.sendOverlayMessage(Component.literal(STYLES[style.getIndex()]));
        }
        cancelDown = cancelNow;
        inspectDown = inspectNow;
        closeDown = closeNow;
        styleDown = styleNow;
    }

    private static boolean isDown(Minecraft client, KeySetting setting) {
        return setting.get() > 0 && InputConstants.isKeyDown(client.getWindow(), setting.get());
    }
}
