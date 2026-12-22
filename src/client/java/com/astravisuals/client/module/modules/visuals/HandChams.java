package com.astravisuals.client.module.modules.visuals;

import com.astravisuals.client.gui.Theme;
import com.astravisuals.client.module.Category;
import com.astravisuals.client.module.Module;
import com.astravisuals.client.module.setting.BooleanSetting;
import com.astravisuals.client.module.setting.ColorSetting;
import com.astravisuals.client.module.setting.ModeSetting;
import com.astravisuals.client.module.setting.NumberSetting;

/** Animated materials and a trailing glow on your own first-person hands; only you see them. */
public final class HandChams extends Module {
    private static HandChams instance;
    private static final int[] GLOWS = {0, 0xBFD6FF, 0xFF7A18, 0x22E6FF, 0xFF4A12, 0xA855FF};

    private final ModeSetting style = add(new ModeSetting("Style",
            new String[]{"Outline", "Liquid Metal", "Fire", "Ocean", "Lava", "Galaxy"}, 0));
    private final ColorSetting color = add(new ColorSetting("Glow color"));
    private final BooleanSetting outline = add(new BooleanSetting("Outline bloom", true));
    private final NumberSetting size = add(new NumberSetting("Glow size", 1f, 0.3f, 2.5f, 0.1f, "x"));
    private final NumberSetting trail = add(new NumberSetting("Trail", 0.8f, 0f, 1f, 0.05f));
    private final NumberSetting fill = add(new NumberSetting("Fill", 0.9f, 0f, 1f, 0.05f));

    public HandChams() {
        super("HandChams", "Liquid metal, fire, ocean or a glowing outline on your hands and held items", Category.VISUALS);
        instance = this;
    }

    public static HandChams active() {
        return instance != null && instance.isEnabled() ? instance : null;
    }

    public int style() { return style.getIndex(); }
    public float size() { return size.get(); }
    public float trail() { return trail.get(); }
    /** The plain outline keeps the hand as it is, with only a light wash of the glow colour. */
    public float fill() { return style.getIndex() == 0 ? fill.get() * 0.35f : fill.get(); }
    public boolean outline() { return outline.get(); }

    public int glow() {
        int auto = style.getIndex() == 0 ? Theme.accent() & 0xFFFFFF : GLOWS[style.getIndex()];
        return color.rgb(auto, 0f) & 0xFFFFFF;
    }
}
