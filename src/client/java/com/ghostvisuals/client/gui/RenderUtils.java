package com.ghostvisuals.client.gui;

import com.ghostvisuals.client.module.Category;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2fStack;

/**
 * Pixel-perfect modern UI rendering toolkit for GhostVisuals.
 * Powered by high-resolution TrueType vector fonts (Inter) and anti-aliased geometry.
 */
public final class RenderUtils {

    public static final FontDescription MODERN_FONT = new FontDescription.Resource(
            Identifier.fromNamespaceAndPath("ghostvisuals", "modern")
    );

    /** Inter's glyphs sit above the vanilla line box centre; this pulls them back down (in font units). */
    private static final float TEXT_DY = 1.7f;

    private RenderUtils() {}

    // ── Modern Anti-Aliased Shapes ────────────────────────────────────
    // ── GPU SDF shapes (see Sdf) ──────────────────────────────────────

    private static final float HAIRLINE = 0.5f;

    private static float scale() {
        return Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
    }

    private static float clamp01(float v) {
        return v < 0f ? 0f : Math.min(v, 1f);
    }

    /** Current pose expressed in absolute framebuffer pixels: device = a * local + t. */
    private record Frame(float a, float d, float tx, float ty, float gs) {
        float x(float v) { return a * v + tx; }
        float y(float v) { return d * v + ty; }
    }

    private static Frame frame(GuiGraphicsExtractor ctx) {
        Matrix3x2fStack p = ctx.pose();
        float gs = scale();
        return new Frame(p.m00() * gs, p.m11() * gs, p.m20() * gs, p.m21() * gs, gs);
    }

    private static void enterDevice(GuiGraphicsExtractor ctx, Frame f) {
        Matrix3x2fStack p = ctx.pose();
        p.pushMatrix();
        p.identity();
        p.scale(1f / f.gs(), 1f / f.gs());
    }

    public static void rounded(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float radius, int color) {
        Sdf.draw(ctx, x, y, w, h, radius, 0f, 0f, color, color);
    }

    public static void roundedGradient(GuiGraphicsExtractor ctx, float x, float y, float w, float h,
                                       float radius, int top, int bottom) {
        Sdf.draw(ctx, x, y, w, h, radius, 0f, 0f, top, bottom);
    }

    public static void border(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float radius, int color) {
        border(ctx, x, y, w, h, radius, color, HAIRLINE);
    }

    public static void border(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float radius,
                              int color, float thickness) {
        Sdf.draw(ctx, x, y, w, h, radius, thickness, 0f, color, color);
    }

    /** Soft elevation shadow; {@code blur} is the falloff distance in GUI units. */
    public static void shadow(GuiGraphicsExtractor ctx, float x, float y, float w, float h,
                              float radius, int blur, int colorRgb, float strength) {
        if (strength <= 0.01f || blur <= 0) return;
        int c = Theme.withAlpha(colorRgb, Math.min(1f, strength));
        Sdf.draw(ctx, x, y + blur * 0.3f, w, h, radius, 0f, blur, c, c);
    }

    public static void glow(GuiGraphicsExtractor ctx, float x, float y, float w, float h,
                            float radius, int spread, int color, float strength) {
        if (strength <= 0.01f) return;
        int c = Theme.mulAlpha(color, Math.min(1f, strength));
        Sdf.draw(ctx, x, y, w, h, radius, 0f, Math.max(2f, spread + 2f), c, c);
    }

    public static void cutout(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float radius, int color, float pad) {
        Sdf.cutout(ctx, x, y, w, h, radius, color, pad);
    }

    public static void hLine(GuiGraphicsExtractor ctx, float x, float y, float w, int color) {
        if (w <= 0f) return;
        Sdf.draw(ctx, x, y, w, Math.max(HAIRLINE, Sdf.px(ctx)), 0f, 0f, 0f, color, color);
    }

    public static void vLine(GuiGraphicsExtractor ctx, float x, float y, float h, int color) {
        if (h <= 0f) return;
        Sdf.draw(ctx, x, y, Math.max(HAIRLINE, Sdf.px(ctx)), h, 0f, 0f, 0f, color, color);
    }

    public static void dot(GuiGraphicsExtractor ctx, float cx, float cy, float radius, int color) {
        rounded(ctx, cx - radius, cy - radius, radius * 2f, radius * 2f, radius, color);
    }

    /** Anti-aliased capsule line, ~1.1 GUI units thick. */
    public static void line(GuiGraphicsExtractor ctx, float x0, float y0, float x1, float y1, int color) {
        Sdf.line(ctx, x0, y0, x1, y1, 1.1f, color);
    }

    // ── Interactive UI Components ─────────────────────────────────────

    public static void toggle(GuiGraphicsExtractor ctx, float x, float y, float w, float h,
                              float animProgress, int accent, int offColor) {
        float r = h / 2f;
        int trackColor = Theme.mix(offColor, accent, animProgress);

        rounded(ctx, x, y, w, h, r, trackColor);
        border(ctx, x, y, w, h, r, Theme.mix(Theme.BORDER_SUBTLE, Theme.withAlpha(accent, 0.4f), animProgress));

        float pad = 2f;
        float knob = h - pad * 2f;
        float kxMin = x + pad;
        float kxMax = x + w - pad - knob;
        float kx = kxMin + (kxMax - kxMin) * animProgress;
        float ky = y + pad;

        if (animProgress > 0.05f) {
            glow(ctx, kx, ky, knob, knob, knob / 2f, 2, accent, 0.35f * animProgress);
        }
        rounded(ctx, kx, ky, knob, knob, knob / 2f, Theme.WHITE);
    }

    public static void sliderTrack(GuiGraphicsExtractor ctx, float x, float y, float w, float h,
                                   float percent, int accent) {
        float r = h / 2f;
        rounded(ctx, x, y, w, h, r, Theme.FIELD_BG);
        border(ctx, x, y, w, h, r, Theme.FIELD_BORDER);

        float fillW = Math.max(r * 2f, w * Math.max(0f, Math.min(1f, percent)));
        rounded(ctx, x, y, fillW, h, r, accent);

        float knobSize = h + 6f;
        float kx = x + (w - knobSize) * Math.max(0f, Math.min(1f, percent));
        float ky = y - (knobSize - h) / 2f;
        shadow(ctx, kx, ky, knobSize, knobSize, knobSize / 2f, 2, 0x000000, 0.35f);
        rounded(ctx, kx, ky, knobSize, knobSize, knobSize / 2f, Theme.WHITE);
        border(ctx, kx, ky, knobSize, knobSize, knobSize / 2f, accent);
    }

    // ── Typography (BKClient MSDF atlases: Medium / Regular) ──────────
    // `scale` keeps the old meaning: font em = scale * 11.

    private static final float BASE_EM = 11f;

    public static float stringWidth(Font font, String text) {
        return Msdf.width(Msdf.Face.MEDIUM, text, BASE_EM);
    }

    public static float stringWidth(Msdf.Face face, String text) {
        return Msdf.width(face, text, BASE_EM);
    }

    /** Draws text left-aligned at x, vertically centred (on cap height) at centerY. */
    public static void textCentered(GuiGraphicsExtractor ctx, Msdf.Face face, String value, float x,
                                    float centerY, int color, float scale) {
        if (value == null || value.isEmpty()) return;
        float em = scale * BASE_EM;
        Msdf.text(ctx, face, value, x, centerY + Msdf.CAP_HEIGHT * 0.5f * em, em, color);
    }

    public static void textCenteredX(GuiGraphicsExtractor ctx, Msdf.Face face, String value, float centerX,
                                     float centerY, int color, float scale) {
        float width = stringWidth(face, value) * scale;
        textCentered(ctx, face, value, centerX - width / 2f, centerY, color, scale);
    }

    public static void textRight(GuiGraphicsExtractor ctx, Msdf.Face face, String value, float rightX,
                                 float centerY, int color, float scale) {
        float width = stringWidth(face, value) * scale;
        textCentered(ctx, face, value, rightX - width, centerY, color, scale);
    }

    public static void textCentered(GuiGraphicsExtractor ctx, Font font, String value, float x,
                                    float centerY, int color, float scale, boolean shadow) {
        textCentered(ctx, Msdf.Face.MEDIUM, value, x, centerY, color, scale);
    }

    public static void text(GuiGraphicsExtractor ctx, Font font, String value, float x, float y,
                            int color, float scale, boolean shadow) {
        textCentered(ctx, Msdf.Face.MEDIUM, value, x, y + 4.5f * scale, color, scale);
    }

    public static void text(GuiGraphicsExtractor ctx, Font font, String value, float x, float y, int color) {
        text(ctx, font, value, x, y, color, 1f, false);
    }

    public static void textRight(GuiGraphicsExtractor ctx, Font font, String value, float rightX,
                                 float centerY, int color, float scale, boolean shadow) {
        textRight(ctx, Msdf.Face.MEDIUM, value, rightX, centerY, color, scale);
    }

    public static void textCenteredX(GuiGraphicsExtractor ctx, Font font, String value, float centerX,
                                     float y, int color, float scale, boolean shadow) {
        textCenteredX(ctx, Msdf.Face.MEDIUM, value, centerX, y + 4.5f * scale, color, scale);
    }

    public static String clip(Font font, String text, float maxW, float scale) {
        if (text == null) return "";
        float w = stringWidth(font, text) * scale;
        if (w <= maxW) return text;
        String ell = "...";
        float ellW = stringWidth(font, ell) * scale;
        for (int i = text.length() - 1; i > 0; i--) {
            if (Character.isHighSurrogate(text.charAt(i - 1))) continue;
            String sub = text.substring(0, i);
            if (stringWidth(font, sub) * scale + ellW <= maxW) {
                return sub + ell;
            }
        }
        return ell;
    }

    // ── Icons (Lucide MSDF glyphs + SDF strokes) ─────────────────────

    private static final float STROKE = 1.1f;

    private static void ring(GuiGraphicsExtractor ctx, float cx, float cy, float r, int color) {
        border(ctx, cx - r, cy - r, r * 2f, r * 2f, r, color, STROKE);
    }

    /** Draws a Lucide glyph centred on (cx, cy) inside a size x size box. */
    public static void lucide(GuiGraphicsExtractor ctx, int codepoint, float cx, float cy, float size, int color) {
        Msdf.icon(ctx, codepoint, cx - size / 2f, cy - size / 2f, size, color);
    }

    public static void drawSearchIcon(GuiGraphicsExtractor ctx, float cx, float cy, int color) {
        ring(ctx, cx - 0.8f, cy - 0.8f, 3.6f, color);
        line(ctx, cx + 1.8f, cy + 1.8f, cx + 4.4f, cy + 4.4f, color);
    }

    public static void drawClearIcon(GuiGraphicsExtractor ctx, float cx, float cy, int color) {
        float s = 2.4f;
        line(ctx, cx - s, cy - s, cx + s, cy + s, color);
        line(ctx, cx - s, cy + s, cx + s, cy - s, color);
    }

    public static void drawSlidersIcon(GuiGraphicsExtractor ctx, float cx, float cy, int color) {
        lucide(ctx, Msdf.PALETTE, cx, cy, 12f, color);
    }

    public static void drawCategoryIcon(GuiGraphicsExtractor ctx, Category category,
                                        float cx, float cy, int color) {
        int glyph = switch (category) {
            case VISUALS -> Msdf.EYE;
            case PLAYER -> Msdf.SWORDS;


            default -> Msdf.MORE;
        };
        lucide(ctx, glyph, cx, cy, 12f, color);
    }
}
