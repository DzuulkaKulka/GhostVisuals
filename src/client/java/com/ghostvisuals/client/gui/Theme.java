package com.ghostvisuals.client.gui;

/**
 * Modern unified design system and color palette for GhostVisuals.
 * Inspired by modern web UI standards (Linear, Vercel, Apple dark mode).
 */
public final class Theme {
    private Theme() {}

    // ── Deep Obsidian & Glass Surfaces ───────────────────────────────
    public static final int WINDOW_TOP     = 0xFF181A1F;
    public static final int WINDOW_BOTTOM  = 0xFF14161A;
    public static final int WINDOW_OVERLAY = 0x8C000000;

    public static final int SIDEBAR_TOP    = 0xFF111317;
    public static final int SIDEBAR_BOTTOM = 0xFF0F1114;
    public static final int SIDEBAR_BORDER = 0xFF23262D;

    public static final int CARD_BG        = 0xFF1E2127;
    public static final int CARD_HOVER     = 0xFF242830;
    public static final int CARD_ACTIVE_BG = 0xFF21252C;
    public static final int CARD_BORDER    = 0xFF2B2F37;
    public static final int CARD_BORDER_HOVER = 0xFF3C424D;

    public static final int FIELD_BG       = 0xFF262A32;
    public static final int FIELD_HOVER    = 0xFF2E333C;
    public static final int FIELD_BORDER   = 0xFF343944;

    public static final int DIVIDER        = 0xFF262A31;
    public static final int BORDER_SUBTLE  = 0xFF30343D;
    public static final int HIGHLIGHT_TOP  = 0x18FFFFFF;

    // ── Typography ───────────────────────────────────────────────────
    public static final int TEXT_PRIMARY   = 0xFFEFF1F5;
    public static final int TEXT_MUTED     = 0xFFA5ACB8;
    public static final int TEXT_DIM       = 0xFF6B7280;
    public static final int TEXT_DARK      = 0xFF444A56;

    // Aliases for compatibility
    public static final int TEXT           = TEXT_PRIMARY;
    public static final int MUTED          = TEXT_MUTED;
    public static final int DIM            = TEXT_DIM;

    // ── Controls & Feedback ──────────────────────────────────────────
    public static final int TOGGLE_OFF     = 0xFF3A3F4A;
    public static final int WHITE          = 0xFFFFFFFF;
    public static final int ONLINE_GREEN   = 0xFF10B981;
    public static final int DANGER         = 0xFFF43F5E;

    // ── Preset Themes ────────────────────────────────────────────────
    public record Preset(String name, float hue, int color) {}

    public static final Preset[] PRESETS = {
        new Preset("Default", -1f, 0xFFE6E8EC),
        new Preset("Violet",  265f, preview(265f)),
        new Preset("Blue",    218f, preview(218f)),
        new Preset("Cyan",    188f, preview(188f)),
        new Preset("Green",   150f, preview(150f)),
        new Preset("Lime",     90f, preview(90f)),
        new Preset("Amber",    45f, preview(45f)),
        new Preset("Orange",   22f, preview(22f)),
        new Preset("Red",     358f, preview(358f)),
        new Preset("Pink",    325f, preview(325f))
    };

    private static int preview(float hue) {
        return hsl(hue, 0.72f, 0.65f);
    }

    private static boolean lyrics = true;
    private static boolean discordStatus = true;

    /** "GhostVisuals" shown on the user's Discord profile. */
    public static boolean discordStatus() {
        return discordStatus;
    }

    public static void setDiscordStatus(boolean value) {
        discordStatus = value;
    }

    /** Synced song lyrics on the Home page. */
    public static boolean lyrics() {
        return lyrics;
    }

    public static void setLyrics(boolean value) {
        lyrics = value;
    }

    /** White by default, the chosen colour otherwise; for switches, sliders and markers. */
    public static int highlight() {
        return isMono() ? 0xFFFAFAFA : accentColor;
    }

    /** Where the category bar sits around the menu. */
    public static final int BAR_BOTTOM = 0, BAR_TOP = 1, BAR_LEFT = 2, BAR_RIGHT = 3;
    private static int bar = BAR_BOTTOM;
    private static boolean barNames;
    private static int columns = 3;
    private static int startPage;
    private static int corners = 100;
    private static int dim = 50;

    public static int bar() {
        return bar;
    }

    public static void setBar(int side) {
        bar = Math.max(0, Math.min(3, side));
    }

    /** Names under the icons of the category bar. */
    public static boolean barNames() {
        return barNames;
    }

    public static void setBarNames(boolean value) {
        barNames = value;
    }

    /** Module cards next to each other, 2 to 4. */
    public static int columns() {
        return columns;
    }

    public static void setColumns(int value) {
        columns = Math.max(2, Math.min(4, value));
    }

    /** The page the menu opens on: 0 Home, 1 all modules, 2 the last one used. */
    public static int startPage() {
        return startPage;
    }

    public static void setStartPage(int value) {
        startPage = Math.max(0, Math.min(2, value));
    }

    /** How round the menu window is, in percent. */
    public static int corners() {
        return corners;
    }

    public static void setCorners(int value) {
        corners = Math.max(0, Math.min(100, value));
    }

    public static float round(float radius) {
        return radius * (.15f + .85f * corners / 100f);
    }

    /** How dark the game gets behind the menu, in percent; 50 is the usual look. */
    public static int dim() {
        return dim;
    }

    public static void setDim(int value) {
        dim = Math.max(0, Math.min(100, value));
    }

    public static int dimColor() {
        return Math.min(235, (background == 0 ? 0x8C : 0x50) * dim / 50) << 24;
    }

    private static boolean bossBars = true;

    /** Whether boss bars sent by the server are drawn. Off hides them for this player only. */
    public static boolean bossBars() {
        return bossBars;
    }

    public static void setBossBars(boolean value) {
        bossBars = value;
    }

    public static void resetLayout() {
        bar = BAR_BOTTOM;
        barNames = false;
        columns = 3;
        startPage = 0;
        corners = 100;
        dim = 50;
    }

    private static float guiScale = 1f;

    public static float guiScale() {
        return guiScale;
    }

    public static void setGuiScale(float value) {
        guiScale = Math.max(0.7f, Math.min(1.3f, value));
    }

    private static boolean toggleSounds = true;

    public static boolean toggleSounds() {
        return toggleSounds;
    }

    public static void setToggleSounds(boolean value) {
        toggleSounds = value;
    }

    private static boolean guiAnimations = true;

    public static boolean guiAnimations() {
        return guiAnimations;
    }

    public static void setGuiAnimations(boolean value) {
        guiAnimations = value;
    }

    /** 0 = solid, 1 = blur, 2 = liquid glass (older configs also used 3 for it). */
    private static int background = 2;

    public static boolean isBlur() {
        return background == 1;
    }

    public static boolean isGlass() {
        return background == 2;
    }

    public static int background() {
        return background;
    }

    public static void setBackground(int mode) {
        background = Math.max(0, Math.min(2, mode));
    }

    public static void setBlur(boolean blur) {
        background = blur ? 1 : 0;
    }

    /** Negative hue means the neutral "Mono" accent. */
    private static float accentHue = -1f;
    private static int accentColor = 0xFFE6E8EC;

    public static float getAccentHue() {
        return accentHue;
    }

    public static boolean isMono() {
        return accentHue < 0f;
    }

    /** Readable text/knob colour to place on top of the accent. */
    public static int onAccent() {
        int r = (accentColor >> 16) & 0xFF, g = (accentColor >> 8) & 0xFF, b = accentColor & 0xFF;
        float lum = (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f;
        return lum > 0.6f ? 0xFF0E0E10 : 0xFFFFFFFF;
    }

    public static void setAccentHue(float degrees) {
        if (degrees < 0f) {
            accentHue = -1f;
            accentColor = 0xFFE6E8EC;
            return;
        }
        accentHue = ((degrees % 360f) + 360f) % 360f;
        accentColor = 0xFF000000 | (hsl(accentHue, 0.72f, 0.65f) & 0x00FFFFFF);
    }

    public static void setPreset(Preset preset) {
        setAccentHue(preset.hue());
    }

    public static int accent() {
        return accentColor;
    }

    public static int accent(float alpha) {
        return withAlpha(accentColor, alpha);
    }

    public static int accentSurface(int base, float amount) {
        return mix(base, accentColor, amount);
    }

    // ── Color Utilities ──────────────────────────────────────────────
    public static int withAlpha(int color, float alpha) {
        int a = Math.max(0, Math.min(255, Math.round(alpha * 255f)));
        return (a << 24) | (color & 0x00FFFFFF);
    }

    public static int mulAlpha(int color, float factor) {
        int a = (color >>> 24);
        return (Math.max(0, Math.min(255, Math.round(a * factor))) << 24) | (color & 0x00FFFFFF);
    }

    public static int mix(int from, int to, float t) {
        if (t <= 0f) return from;
        if (t >= 1f) return to;
        int a1 = (from >>> 24), r1 = (from >> 16) & 0xFF, g1 = (from >> 8) & 0xFF, b1 = from & 0xFF;
        int a2 = (to >>> 24), r2 = (to >> 16) & 0xFF, g2 = (to >> 8) & 0xFF, b2 = to & 0xFF;
        int a = Math.round(a1 + (a2 - a1) * t);
        int r = Math.round(r1 + (r2 - r1) * t);
        int g = Math.round(g1 + (g2 - g1) * t);
        int b = Math.round(b1 + (b2 - b1) * t);
        return (a << 24) | (r << 16) | (g << 8) | b;
    }

    public static int hsl(float h, float s, float l) {
        float c = (1f - Math.abs(2f * l - 1f)) * s;
        float x = c * (1f - Math.abs((h / 60f) % 2f - 1f));
        float m = l - c / 2f;
        float r;
        float g;
        float b;
        int sector = (int) (h / 60f) % 6;
        switch (sector) {
            case 0 -> { r = c; g = x; b = 0f; }
            case 1 -> { r = x; g = c; b = 0f; }
            case 2 -> { r = 0f; g = c; b = x; }
            case 3 -> { r = 0f; g = x; b = c; }
            case 4 -> { r = x; g = 0f; b = c; }
            default -> { r = c; g = 0f; b = x; }
        }
        int ri = Math.max(0, Math.min(255, Math.round((r + m) * 255f)));
        int gi = Math.max(0, Math.min(255, Math.round((g + m) * 255f)));
        int bi = Math.max(0, Math.min(255, Math.round((b + m) * 255f)));
        return 0xFF000000 | (ri << 16) | (gi << 8) | bi;
    }
}
