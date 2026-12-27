package com.astravisuals.client.module.modules.visuals;

import com.astravisuals.client.module.Category;
import com.astravisuals.client.module.Module;
import com.astravisuals.client.module.setting.NumberSetting;

/** Colour grading of the world. The HUD and menus keep their own colours. */
public final class ColorSaturation extends Module {
    private static ColorSaturation instance;
    private final NumberSetting saturation = add(new NumberSetting("Saturation", 1.3f, 0f, 2.5f, 0.05f, "x").asPercent(1f));
    private final NumberSetting vibrance = add(new NumberSetting("Vibrance", 0.2f, 0f, 1f, 0.05f).asPercent());
    private final NumberSetting contrast = add(new NumberSetting("Contrast", 1f, 0.6f, 1.6f, 0.05f, "x").asPercent(1f));
    private final NumberSetting brightness = add(new NumberSetting("Brightness", 1f, 0.6f, 1.5f, 0.05f, "x").asPercent(1f));
    private final NumberSetting warmth = add(new NumberSetting("Warmth", 0f, -1f, 1f, 0.05f).asSignedPercent());

    public ColorSaturation() {
        super("ColorSaturation", "Stronger or softer colours, contrast and warmth", Category.VISUALS);
        instance = this;
    }

    public static ColorSaturation active() {
        return instance != null && instance.isEnabled() ? instance : null;
    }

    public float saturation() { return saturation.get(); }
    public float vibrance() { return vibrance.get(); }
    public float contrast() { return contrast.get(); }
    public float brightness() { return brightness.get(); }
    public float warmth() { return warmth.get(); }
}
