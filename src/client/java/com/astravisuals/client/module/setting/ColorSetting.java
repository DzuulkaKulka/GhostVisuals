package com.astravisuals.client.module.setting;

/** A colour picked in the GUI: automatic (the effect's own colour), rainbow, or a fixed RGB value. */
public final class ColorSetting extends Setting {
    public static final int AUTO = -1, RAINBOW = -2;
    /** Order of the colour list used by configs saved before this setting existed. */
    private static final int[] OLD_CHOICES = {AUTO, RAINBOW, 0xFFFFFF, 0xFF4455, 0x55FF88, 0x55AAFF, 0xFF77CC, 0xFFC933};

    private int value;

    public ColorSetting(String name) {
        this(name, AUTO);
    }

    public ColorSetting(String name, int defaultValue) {
        super(name);
        this.value = defaultValue;
    }

    public int get() {
        return value;
    }

    public void set(int value) {
        this.value = value == AUTO || value == RAINBOW ? value : value & 0xFFFFFF;
    }

    public boolean isAuto() {
        return value == AUTO;
    }

    /** The colour to draw with. {@code auto} is used while nothing is picked; {@code shift} moves along the rainbow. */
    public int rgb(int auto, float shift) {
        if (value == AUTO) return auto & 0xFFFFFF;
        if (value == RAINBOW) return rainbow((System.currentTimeMillis() % 4000L) / 4000f + shift);
        return value;
    }

    public void setHue(float hue) {
        value = hueColor(Math.max(0f, Math.min(0.999f, hue)));
    }

    public static int hueColor(float hue) {
        return java.awt.Color.HSBtoRGB(hue, 0.78f, 1f) & 0xFFFFFF;
    }

    private static int rainbow(float hue) {
        return java.awt.Color.HSBtoRGB(hue - (float) Math.floor(hue), 0.75f, 1f) & 0xFFFFFF;
    }

    public String save() {
        return value == AUTO ? "auto" : value == RAINBOW ? "rainbow" : String.format("#%06X", value);
    }

    public void load(String text) {
        if (text.equals("auto")) value = AUTO;
        else if (text.equals("rainbow")) value = RAINBOW;
        else if (text.matches("#[0-9a-fA-F]{6}")) value = Integer.parseInt(text.substring(1), 16);
        else if (text.matches("[0-7]")) value = OLD_CHOICES[Integer.parseInt(text)];
    }
}
