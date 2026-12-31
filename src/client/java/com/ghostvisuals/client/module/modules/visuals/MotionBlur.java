package com.ghostvisuals.client.module.modules.visuals;

import com.ghostvisuals.client.module.Category;
import com.ghostvisuals.client.module.Module;
import com.ghostvisuals.client.module.setting.NumberSetting;

/** Blends each frame with the one before it, so fast movement smears. */
public final class MotionBlur extends Module {
    private static MotionBlur instance;
    private final NumberSetting strength = add(new NumberSetting("Strength", 4f, 0f, 9f, 1f).asPercent());

    public MotionBlur() {
        super("MotionBlur", "Smooth smear when you look around or move", Category.VISUALS);
        instance = this;
    }

    public static MotionBlur active() {
        return instance != null && instance.isEnabled() && instance.strength.get() > 0f ? instance : null;
    }

    /** Share of the previous picture kept at 60 frames per second. */
    public float weight() {
        return 0.12f * Math.min(1f, strength.get()) + strength.get() * 0.085f;
    }
}
