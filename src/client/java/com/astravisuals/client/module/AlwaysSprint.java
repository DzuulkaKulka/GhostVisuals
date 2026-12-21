package com.astravisuals.client.module;

public final class AlwaysSprint extends Module {
    private static AlwaysSprint instance;

    public AlwaysSprint() {
        super("AlwaysSprint", "Automatically request sprint while moving forward", Category.MOVEMENT);
        instance = this;
    }

    @Override public boolean isRisky() { return true; }

    public static boolean active() {
        return instance != null && instance.isEnabled() && !SafeMode.isOn();
    }
}