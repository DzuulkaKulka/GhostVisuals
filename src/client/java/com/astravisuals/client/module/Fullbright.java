package com.astravisuals.client.module;

public final class Fullbright extends Module {
    private static Fullbright instance;

    public Fullbright() {
        super("Fullbright", "Everything is fully lit, also in caves and at night", Category.VISUALS);
        instance = this;
    }

    public static boolean active() {
        return instance != null && instance.isEnabled();
    }
}
