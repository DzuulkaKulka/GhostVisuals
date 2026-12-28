package com.ghostvisuals.client.module.modules.visuals;

import com.ghostvisuals.client.karambit.SzponModule;
import com.ghostvisuals.client.knife.ButterflyModule;
import com.ghostvisuals.client.m9.M9Module;
import com.ghostvisuals.client.module.Category;
import com.ghostvisuals.client.module.Module;
import com.ghostvisuals.client.module.ModuleManager;
import com.ghostvisuals.client.module.setting.KeySetting;
import com.ghostvisuals.client.module.setting.ModeSetting;
import com.ghostvisuals.client.module.setting.NumberSetting;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** Every sword in your hand looks and moves like a karambit, a butterfly knife or an M9 Bayonet. Only the looks change. */
public class KnifeModule extends Module {
    /** In the order of the KnifeStyle values of all knives; the chosen one is saved like any other setting. */
    private static final String[] STYLES = {"Default", "Fade", "Ruby", "Sapphire", "Emerald", "Black Pearl",
            "White", "Purple", "Pink", "Black", "Gold"};
    private static final String[] KNIVES = {"Karambit", "Butterfly", "M9 Bayonet"};
    private static final int KARAMBIT = 0;
    private static final int BUTTERFLY = 1;
    private static final int M9 = 2;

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
        super("KnifeChanger", "Your sword looks and moves like a karambit, a butterfly knife or an M9 Bayonet", Category.VISUALS);
        knife = add(new ModeSetting("Knife", KNIVES, KARAMBIT).showWhen(() -> false));
        style = add(new ModeSetting("Style", STYLES, 0).showWhen(() -> false));
        volume = add(new NumberSetting("Volume", 1f, 0f, 1f, 0.05f).asPercent());
        inspect = add(new KeySetting("Inspect knife", GLFW.GLFW_KEY_V));
        cancel = add(new KeySetting("Cancel animation", GLFW.GLFW_KEY_R));
        closeOpen = add(new KeySetting("Close / open", GLFW.GLFW_KEY_G).showWhen(() -> knife.getIndex() == BUTTERFLY));
        nextStyle = add(new KeySetting("Next style", GLFW.GLFW_KEY_UNKNOWN));
    }

    /** The knives are picked on the Cosmetics page; this module only does the work. */
    @Override
    public String getTitle() {
        return "Melee";
    }

    @Override
    public boolean isListed() {
        return false;
    }

    @Override
    public boolean isQuiet() {
        return true;
    }

    public static String[] knives() {
        return KNIVES.clone();
    }

    public static String[] styles() {
        return STYLES.clone();
    }

    /** Skins keep the names players know from other games in every language; only plain colours are translated. */
    public static String styleName(int style) {
        return style >= 1 && style <= 5 ? STYLES[style] : com.ghostvisuals.client.Lang.t(STYLES[style]);
    }

    public boolean isWearing(int knife, int style) {
        return isEnabled() && this.knife.getIndex() == knife && this.style.getIndex() == style;
    }

    /** The chosen knife in words, "Karambit Sapphire". */
    public String worn() {
        return name(knife.getIndex(), style.getIndex());
    }

    public static String name(int knife, int style) {
        return style == 0 ? KNIVES[knife] : KNIVES[knife] + " " + styleName(style);
    }

    public void equip(int knife, int style) {
        this.knife.setIndex(knife);
        this.style.setIndex(style);
        setEnabled(true);
        apply();
    }

    /** The licences of the karambit and M9 models ask for these lines. The M9 may not be sold or put behind a rank. */
    @Override
    public String getCredit() {
        return "Karambit: model Yukio (Sketchfab), CC BY 4.0, modified\n"
                + "M9 Bayonet: model lokeig (Sketchfab), CC BY-NC 4.0, modified";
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

    private boolean cancelKnife() {
        return switch (knife.getIndex()) {
            case BUTTERFLY -> ButterflyModule.cancel();
            case M9 -> M9Module.cancel();
            default -> SzponModule.cancel();
        };
    }

    private void inspectKnife() {
        switch (knife.getIndex()) {
            case BUTTERFLY -> ButterflyModule.inspect();
            case M9 -> M9Module.inspect();
            default -> SzponModule.inspect();
        }
    }

    private void apply() {
        // the old knife goes off before the new one comes on, so there are never two at once
        int on = isEnabled() ? knife.getIndex() : -1;
        if (on != KARAMBIT) SzponModule.setEnabled(false);
        if (on != BUTTERFLY) ButterflyModule.setEnabled(false);
        if (on != M9) M9Module.setEnabled(false);
        if (on == KARAMBIT) SzponModule.setEnabled(true);
        if (on == BUTTERFLY) ButterflyModule.setEnabled(true);
        if (on == M9) M9Module.setEnabled(true);
        ButterflyModule.setStyle(com.ghostvisuals.client.knife.KnifeStyle.values()[style.getIndex()]);
        SzponModule.setStyle(com.ghostvisuals.client.karambit.KnifeStyle.values()[style.getIndex()]);
        M9Module.setStyle(com.ghostvisuals.client.m9.KnifeStyle.values()[style.getIndex()]);
        ButterflyModule.setSoundVolume(volume.get());
        SzponModule.setSoundVolume(volume.get());
        M9Module.setSoundVolume(volume.get());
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
        boolean cancelled = ready && cancelNow && !cancelDown && cancelKnife();
        if (ready && inspectNow && !inspectDown && !(cancelled && inspect.get() == cancel.get())) {
            inspectKnife();
        }
        if (ready && closeNow && !closeDown && knife.getIndex() == BUTTERFLY) ButterflyModule.toggleClosed();
        if (ready && styleNow && !styleDown) {
            style.setIndex((style.getIndex() + 1) % STYLES.length);
            apply();
            client.player.sendOverlayMessage(Component.literal(styleName(style.getIndex())));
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
