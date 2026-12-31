package com.ghostvisuals.client.module.modules.visuals;

import com.ghostvisuals.client.module.Category;
import com.ghostvisuals.client.module.Module;
import com.ghostvisuals.client.module.setting.ModeSetting;
import com.ghostvisuals.client.module.setting.NumberSetting;

/** Draws the world as if the screen had another shape (stretched resolution look). */
public final class AspectRatio extends Module {
    private static AspectRatio instance;
    private static final float[] RATIOS = {4f / 3f, 5f / 4f, 16f / 10f, 1f, 16f / 9f, 21f / 9f};
    private final ModeSetting ratio = add(new ModeSetting("Ratio",
            new String[]{"4:3", "5:4", "16:10", "1:1", "16:9", "21:9", "Custom"}, 0)
            .listed("1:1", "5:4", "4:3", "16:10", "16:9", "21:9", "Custom").lineAbove(6));
    private final NumberSetting custom = add(new NumberSetting("Custom ratio", 1.5f, 0.8f, 3f, 0.05f));

    public AspectRatio() {
        super("AspectRatio", "Stretch the world like 4:3 and other screen shapes", Category.VISUALS);
        instance = this;
        custom.showWhen(() -> ratio.getIndex() == RATIOS.length);
    }

    /** Width over height the world should use, or {@code original}. */
    public static float ratio(float original) {
        if (instance == null || !instance.isEnabled()) return original;
        int i = instance.ratio.getIndex();
        return i < RATIOS.length ? RATIOS[i] : instance.custom.get();
    }
}
