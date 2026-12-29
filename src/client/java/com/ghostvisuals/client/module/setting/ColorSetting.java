package com.ghostvisuals.client.module.setting;

/** A colour picked in the GUI: automatic (the effect's own colour), rainbow, or a fixed RGB value. */
public final class ColorSetting extends Setting {
    public static final int AUTO = -1, RAINBOW = -2;
    /** Order of the colour list used by configs saved before this setting existed. */
    private static final int[] OLD_CHOICES = {AUTO, RAINBOW, 0xFFFFFF, 0xFF4455, 0x55FF88, 0x55AAFF, 0xFF77CC, 0xFFC933};

    private int value;
    private int auto = -1;

    public ColorSetting(String name) {
        this(name, AUTO);
    }

    public ColorSetting(String name, int defaultValue) {
        super(name);
        this.value = defaultValue;
    }

    /** For settings whose automatic colour is a fixed one instead of the client accent. */
    public ColorSetting withAuto(int rgb) {
        auto = rgb & 0xFFFFFF;
        return this;
    }

    private boolean rainbow = true;

    /** For colours that cannot change all the time. */
    public ColorSetting withoutRainbow() {
        rainbow = false;
        return this;
    }

    /** The ready colours in the GUI, from the left: automatic, rainbow, white, black. */
    public int[] choices() {
        return rainbow ? new int[]{AUTO, RAINBOW, 0xFFFFFF, 0} : new int[]{AUTO, 0xFFFFFF, 0};
    }

    /** The colour shown for "automatic" in the GUI. */
    public int auto(int accent) {
        return auto >= 0 ? auto : accent;
    }

    public int get() {
        return value;
    }

    public void set(int value) {
        if (value == RAINBOW && !rainbow) value = AUTO;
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

    /** Reads "#RRGGBB", "RRGGBB" or the short "RGB"; -1 when it is none of them. */
    public static int parseHex(String text) {
        String hex = text.trim().replaceFirst("^(#|0[xX])", "");
        if (hex.matches("[0-9a-fA-F]{3}")) hex = hex.replaceAll("(.)", "$1$1");
        return hex.matches("[0-9a-fA-F]{6}") ? Integer.parseInt(hex, 16) : -1;
    }

    public String save() {
        return value == AUTO ? "auto" : value == RAINBOW ? "rainbow" : String.format("#%06X", value);
    }

    public void load(String text) {
        if (text.equals("auto")) value = AUTO;
        else if (text.equals("rainbow")) set(RAINBOW);
        else if (text.matches("#[0-9a-fA-F]{6}")) value = Integer.parseInt(text.substring(1), 16);
        else if (text.matches("[0-7]")) value = OLD_CHOICES[Integer.parseInt(text)];
    }
}
