package com.ghostvisuals.client.gui;

import com.ghostvisuals.client.module.setting.ModeSetting;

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

    /** What the menus show: an index into {@link #BACKGROUNDS} or, from its end on, the number of an own picture. */
    static int choice() {
        String own = MenuStore.ownBackground();
        int id = own.isEmpty() ? -1 : OwnPhotos.find(own);
        return id < 0 ? BACKGROUND.getIndex() : BACKGROUNDS.length + id;
    }

    static boolean own(int choice) {
        return choice >= BACKGROUNDS.length;
    }

    static void choose(int choice) {
        if (own(choice)) {
            MenuStore.ownBackground(OwnPhotos.name(choice - BACKGROUNDS.length));
        } else {
            MenuStore.ownBackground("");
            BACKGROUND.setIndex(choice);
        }
    }

    /** All that can be chosen now, in the order of the picker. */
    static java.util.List<Integer> choices() {
        java.util.List<Integer> all = new java.util.ArrayList<>();
        for (int i = 0; i < BACKGROUNDS.length; i++) all.add(i);
        for (int id : OwnPhotos.list()) all.add(BACKGROUNDS.length + id);
        return all;
    }

    static void cycle(int step) {
        java.util.List<Integer> all = choices();
        choose(all.get(Math.floorMod(all.indexOf(choice()) + step, all.size())));
    }
}
