package com.ghostvisuals.client.gui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;

/** Small drawings shared by the Ghost menus. */
public final class MenuDraw {

    private MenuDraw() {}

    static void skipIcon(GuiGraphicsExtractor ctx, float cx, float cy, float k, float dir, int color) {
        softTriangle(ctx, cx - 5.5f * k * dir, cx + 3f * k * dir, cy, 5.2f * k, color);
        RenderUtils.rounded(ctx, cx + (dir > 0f ? 3.7f : -5.7f) * k, cy - 5.2f * k, 2f * k, 10.4f * k, 1f * k, color);
    }

    /** Filled triangle with round corners, from its flat side at {@code base} to its {@code tip}. */
    static void softTriangle(GuiGraphicsExtractor ctx, float base, float tip, float cy, float half, int color) {
        float r = 1.1f, side = Math.signum(tip - base), b = base + r * side, t = tip - r * side, h = half - r;
        // corners go the same way round as every other shape, whichever side the tip is on
        Tri.draw(ctx, b, cy - h * side, b, cy + h * side, t, cy, color);
        Sdf.line(ctx, b, cy - h, t, cy, r * 2f, color);
        Sdf.line(ctx, t, cy, b, cy + h, r * 2f, color);
        Sdf.line(ctx, b, cy + h, b, cy - h, r * 2f, color);
    }

    static void field(GuiGraphicsExtractor ctx, float x, float y, float w, float h, boolean focused) {
        RenderUtils.rounded(ctx, x, y, w, h, 5f, 0xFF0E0E10);
        RenderUtils.border(ctx, x, y, w, h, 5f, focused ? Theme.highlight() : 0xFF404044);
    }

    static int white(float alpha) {
        return Theme.withAlpha(0xFFFFFF, alpha);
    }

    static void click() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f));
    }

    static boolean inside(double mx, double my, float x, float y, float w, float h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    /** The very same material as the client's own window and dock, in the style chosen in Appearance. */
    public static void glass(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float radius, float alpha) {
        if (Theme.background() == 0) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.gui.screen() instanceof GhostGridScreen) {
                Glass.solidCard(ctx, x, y, w, h, radius, 0f, 0f, alpha);
            } else {
                Glass.solid(ctx, x, y, w, h, radius, alpha);
            }
        } else if (Theme.isBlur()) {
            Glass.frost(ctx, x, y, w, h, radius, alpha, .58f);
        } else if (GlassBackdrop.ready()) {
            float rim = Math.clamp(Math.min(w, h) * .3f, .5f, 18f);
            Glass.menu(ctx, x, y, w, h, radius, Glass.tint(Glass.TINT), alpha, Glass.BLUR, rim);
        } else {
            RenderUtils.rounded(ctx, x, y, w, h, radius, Theme.withAlpha(0x101116, .62f * alpha));
        }
    }

    /** A small panel that floats over everything else, cut from the same material. */
    public static void floating(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float radius, float alpha) {
        if (Theme.background() != 0) RenderUtils.shadow(ctx, x, y, w, h, radius, 10, 0x000000, .45f * alpha);
        if (Theme.background() == 0) Glass.solid(ctx, x, y, w, h, radius, alpha);
        else glass(ctx, x, y, w, h, radius, alpha);
    }

    /** Five rising bars; while waiting for the answer a wave runs through them. Right edge at {@code right}. */
    static void bars(GuiGraphicsExtractor ctx, float right, float bottom, long ping, boolean waiting, int colour,
                     float alpha) {
        int lit = ping < 0 ? 0 : ping < 75 ? 5 : ping < 150 ? 4 : ping < 300 ? 3 : ping < 600 ? 2 : 1;
        int wave = (int) (System.currentTimeMillis() / 130L % 8L);
        for (int i = 0; i < 5; i++) {
            float h = 2.4f + i * 1.35f, x = right - 12f + i * 2.5f;
            boolean on = waiting ? i == wave || i == 8 - wave : i < lit;
            RenderUtils.rounded(ctx, x, bottom - h, 1.7f, h, .6f,
                    on ? Theme.withAlpha(waiting ? 0xFFFFFF : colour, .95f * alpha) : white(.18f * alpha));
        }
    }

    /** A status light; it breathes while the answer is still on its way. */
    static void light(GuiGraphicsExtractor ctx, float cx, float cy, float size, int colour, float alpha) {
        float breath = colour != ServerPings.WAIT || !Theme.guiAnimations() ? 1f
                : .55f + .45f * (float) Math.sin(System.currentTimeMillis() % 1000L / 1000.0 * Math.PI * 2);
        if (Theme.background() != 0 && colour == ServerPings.GOOD) RenderUtils.glow(ctx, cx - size / 2f, cy - size / 2f, size, size, size / 2f, 2,
                Theme.withAlpha(colour, 1f), .35f * alpha);
        RenderUtils.rounded(ctx, cx - size / 2f, cy - size / 2f, size, size, size / 2f,
                Theme.withAlpha(colour, alpha * breath));
    }

    static void pencil(GuiGraphicsExtractor ctx, float cx, float cy, int color) {
        RenderUtils.line(ctx, cx - 2.6f, cy + 2.6f, cx + 2.4f, cy - 2.4f, color);
        RenderUtils.line(ctx, cx - 3.6f, cy + 3.6f, cx - 2.6f, cy + 2.6f, Theme.mulAlpha(color, .6f));
        RenderUtils.line(ctx, cx + .8f, cy + 3.7f, cx + 3.6f, cy + 3.7f, color);
    }

    /** The layout switch: 0 tiles, 1 list, 2 cards, 3 small tiles. */
    static void layoutIcon(GuiGraphicsExtractor ctx, int layout, float cx, float cy, int color) {
        switch (layout) {
            case 0 -> grid(ctx, cx, cy, 2, 3.6f, 1.2f, color);
            case 3 -> grid(ctx, cx, cy, 3, 2.1f, 1.1f, color);
            case 1 -> {
                for (int i = -1; i <= 1; i++) RenderUtils.rounded(ctx, cx - 4.3f, cy - .8f + i * 3.2f, 8.6f, 1.6f, .7f, color);
            }
            default -> {
                for (int i = 0; i < 2; i++) RenderUtils.rounded(ctx, cx - 4.3f, cy - 4.1f + i * 4.5f, 8.6f, 3.7f, 1.1f, color);
            }
        }
    }

    private static void grid(GuiGraphicsExtractor ctx, float cx, float cy, int n, float cell, float gap, int color) {
        float whole = n * cell + (n - 1) * gap;
        for (int i = 0; i < n * n; i++) {
            RenderUtils.rounded(ctx, cx - whole / 2f + i % n * (cell + gap), cy - whole / 2f + i / n * (cell + gap),
                    cell, cell, cell * .28f, color);
        }
    }
}
