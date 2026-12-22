package com.astravisuals.client.gui;

import com.astravisuals.client.module.setting.ModeSetting;

/** The Ghost main menu: switched in Appearance, its background picked on the menu itself. */
public final class MenuOptions {
    public static final String[] BACKGROUNDS = {"Auto", "Color", "Fire", "Boreal", "White", "Amethyst", "Sakura",
            "Glacier", "Eclipse", "Lagoon", "Honey", "Midnight", "Opal", "Graphite"};

    private static final ModeSetting BACKGROUND = new ModeSetting("Background", BACKGROUNDS, 0);
    private static boolean enabled = true;

    private MenuOptions() {
    }

    public static boolean enabled() {
        return enabled;
    }

    public static void setEnabled(boolean value) {
        enabled = value;
    }

    public static ModeSetting background() {
        return BACKGROUND;
    }
}
