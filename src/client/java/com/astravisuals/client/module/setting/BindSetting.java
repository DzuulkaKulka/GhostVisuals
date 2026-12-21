package com.astravisuals.client.module.setting;

/** Marker for the "Keybind" row every module shows first in its settings (key + Hold/Toggle). */
public final class BindSetting extends Setting {
    public static final BindSetting INSTANCE = new BindSetting();

    private BindSetting() {
        super("Keybind");
    }
}
