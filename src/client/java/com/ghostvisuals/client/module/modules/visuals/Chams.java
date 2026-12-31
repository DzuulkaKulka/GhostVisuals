package com.ghostvisuals.client.module.modules.visuals;

import com.ghostvisuals.client.gui.Theme;
import com.ghostvisuals.client.module.Category;
import com.ghostvisuals.client.module.Module;
import com.ghostvisuals.client.module.setting.BooleanSetting;
import com.ghostvisuals.client.module.setting.ColorSetting;
import com.ghostvisuals.client.module.setting.ModeSetting;
import com.ghostvisuals.client.module.setting.NumberSetting;

/** Settings shared by the hand and player chams. */
public abstract class Chams extends Module {
    private static final int[] GLOWS = {0, 0xBFD6FF, 0xFF7A18, 0x22E6FF, 0xFF4A12, 0xA855FF};

    private final ModeSetting style = add(new ModeSetting("Style",
            new String[]{"Color", "Liquid Metal", "Fire", "Ocean", "Lava", "Galaxy"}, 0));
    private final ColorSetting color = add(new ColorSetting("Glow color"));
    private final BooleanSetting outline = add(new BooleanSetting("Outline bloom", true));
    private final NumberSetting size = add(new NumberSetting("Glow size", 1f, 0.3f, 2.5f, 0.1f, "x").asPercent(1f).showWhen(outline::get));
    private final NumberSetting trail = add(new NumberSetting("Trail", 0.8f, 0f, 1f, 0.05f).asPercent());
    private final NumberSetting fill = add(new NumberSetting("Fill", 0.9f, 0f, 1f, 0.05f).asPercent().showWhen(() -> !plain()));
    private final NumberSetting colorFill = add(new NumberSetting("Color fill", 0.3f, 0f, 1f, 0.05f).asPercent().showWhen(this::plain));

    protected Chams(String name, String description) {
        super(name, description, Category.VISUALS);
    }

    public int style() { return style.getIndex(); }
    public float size() { return size.get(); }
    public float trail() { return trail.get(); }
    private boolean plain() { return style.getIndex() == 0; }
    /** The plain colour has a slider of its own: a light wash by default, the solid colour at 100%. */
    public float fill() { return plain() ? colorFill.get() : fill.get(); }
    /** "Color fill" used to be the same slider as "Fill", worth about a third of what it said. */
    public static float oldColorFill(float fill) { return fill * 0.35f; }
    public boolean outline() { return outline.get(); }

    public int glow() {
        int auto = style.getIndex() == 0 ? Theme.accent() & 0xFFFFFF : GLOWS[style.getIndex()];
        return color.rgb(auto, 0f) & 0xFFFFFF;
    }
}
