package com.astravisuals.client.module;

import com.astravisuals.client.module.setting.NumberSetting;

/** How far the F5 camera stays from the player. Walls still stop it, the same as in vanilla. */
public final class CameraDistance extends Module {
    private static CameraDistance instance;
    private final NumberSetting distance = add(new NumberSetting("Distance", 10f, 2f, 30f, 0.5f, " blocks"));

    public CameraDistance() {
        super("CameraDistance", "Move the F5 camera further from your character, up to 30 blocks", Category.VISUALS);
        instance = this;
    }

    /** {@code vanilla} is the distance the game wants (4 blocks unless a mount or an attribute changes it). */
    public static float distance(float vanilla) {
        // The setting is for a normal sized player; bigger mounts still push the camera further out.
        return instance != null && instance.isEnabled() ? instance.distance.get() * Math.max(1f, vanilla / 4f) : vanilla;
    }
}
