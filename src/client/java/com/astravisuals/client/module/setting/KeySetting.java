package com.astravisuals.client.module.setting;

/** A key that belongs to one action of a module. GLFW_KEY_UNKNOWN (-1) means no key. */
public final class KeySetting extends Setting {
    private int key;

    public KeySetting(String name, int defaultKey) {
        super(name);
        this.key = defaultKey;
    }

    public int get() {
        return key;
    }

    public void set(int key) {
        this.key = key;
    }
}
