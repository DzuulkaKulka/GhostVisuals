package com.astravisuals.client.module.modules.visuals;

/** Animated materials and a trailing glow on your own first-person hands; only you see them. */
public final class HandChams extends Chams {
    private static HandChams instance;

    public HandChams() {
        super("HandChams", "Liquid metal, fire, ocean or a glowing outline on your hands and held items");
        instance = this;
    }

    public static HandChams active() {
        return instance != null && instance.isEnabled() ? instance : null;
    }
}
