package com.ghostvisuals.client.hud;

import com.ghostvisuals.client.gui.Msdf;
import com.ghostvisuals.client.gui.RenderUtils;
import com.ghostvisuals.client.gui.Theme;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Shared look of every HUD element: liquid glass, frosted blur or opaque. */
public final class HudStyle {

    public static final int PANEL = 0xCE101011;
    public static final int LINE = 0x1FFFFFFF;
    public static final int INK = 0xFFF6F6F6;
    public static final int MUTED = 0xFFB7B7B9;
    public static final int GREEN = 0xFF4ADE80;
    public static final int AMBER = 0xFFE9B949;
    public static final int RED = 0xFFF87171;

    public static final float PAD_X = 6f;
    public static final float PAD_Y = 3.5f;
    public static final float ROW_H = 9.5f;
    public static final float ROW_EM = 7f;
    public static final float TITLE_EM = 7.5f;
    public static final float SMALL_EM = 6f;

    /** Space between tiles that stand on their own instead of sharing one panel. */
    public static final float TILE_GAP = 1.5f;

    private HudStyle() {}

    /** The "one panel or separate tiles" choice of elements that show several things. */
    public static com.ghostvisuals.client.module.setting.ModeSetting tileSetting() {
        return new com.ghostvisuals.client.module.setting.ModeSetting("Style", new String[] { "One panel", "Tiles" }, 0);
    }

    /** The background of one tile. */
    public static void tile(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float alpha) {
        surface(ctx, x, y, w, h, Math.min(5f, h / 2f), PANEL, alpha);
    }

    public static float s(float em) {
        return em / 11f;
    }

    public static float width(Msdf.Face face, String text, float em) {
        return RenderUtils.stringWidth(face, text) * s(em);
    }

    public static void text(GuiGraphicsExtractor ctx, Msdf.Face face, String text, float x, float cy, int color, float em) {
        RenderUtils.textCentered(ctx, face, text, x, cy, color, s(em));
    }

    public static void panel(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float alpha) {
        float r = radius(h);
        surface(ctx, x, y, w, h, r, PANEL, alpha);
    }

    /** Island-like corners: a single row becomes a capsule, taller panels get soft, large corners. */
    public static float radius(float h) {
        return Math.min(h / 2f, 7f);
    }

    /** True when HUD panels are drawn as liquid glass (follows the GUI background setting). */
    public static boolean glass() {
        return Theme.isGlass() && com.ghostvisuals.client.gui.Glass.available();
    }

    /**
     * A HUD background: liquid glass when the GUI uses glass, frosted blur in Blur mode, and an opaque panel in Solid mode.
     */
    public static void surface(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float r, int solid, float alpha) {
        if (glass()) {
            com.ghostvisuals.client.gui.Glass.hud(ctx, x, y, w, h, r, alpha);
        } else if (Theme.isBlur()) {
            com.ghostvisuals.client.gui.Glass.frost(ctx, x, y, w, h, r, alpha, .50f);
        } else {
            com.ghostvisuals.client.gui.Glass.solid(ctx, x, y, w, h, r, alpha);
        }
    }

    /** {@link #surface} with a soft hill under the panel; {@code h} includes the hill of the given depth. */
    public static void hump(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float bumpHalf,
                            float depth, float alpha) {
        if (glass()) {
            com.ghostvisuals.client.gui.Glass.hudHump(ctx, x, y, w, h, bumpHalf, depth, alpha);
        } else if (Theme.isBlur()) {
            com.ghostvisuals.client.gui.Glass.frostHump(ctx, x, y, w, h, bumpHalf, depth, alpha, .50f);
        } else {
            com.ghostvisuals.client.gui.Glass.solidHump(ctx, x, y, w, h, bumpHalf, depth, alpha);
        }
    }

    public static int a(int color, float alpha) {
        return Theme.mulAlpha(color, alpha);
    }
}
