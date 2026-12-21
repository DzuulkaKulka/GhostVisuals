package com.astravisuals.client.module.modules.visuals;

import com.astravisuals.client.module.Category;
import com.astravisuals.client.module.Module;
import com.astravisuals.client.module.setting.ModeSetting;

/** Replaces the title screen with the Ghost menu; see {@link com.astravisuals.client.gui.GhostMenuScreen}. */
public class MainMenu extends Module {
    public static final String[] BACKGROUNDS = {"Auto", "Color", "Fire", "Boreal", "White", "Amethyst", "Sakura",
            "Glacier", "Eclipse", "Lagoon", "Honey", "Midnight", "Opal", "Graphite"};

    private final ModeSetting background = add(new ModeSetting("Background", BACKGROUNDS, 0));

    public MainMenu() {
        super("MainMenu", "Liquid Glass title screen with living backgrounds", Category.VISUALS);
        setEnabled(true);
    }

    public ModeSetting background() {
        return background;
    }
}
