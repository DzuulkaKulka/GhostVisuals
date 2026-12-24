package com.astravisuals.client.hud;

import com.astravisuals.client.gui.Msdf;
import com.astravisuals.client.gui.RenderUtils;
import com.astravisuals.client.gui.Sdf;
import com.astravisuals.client.gui.Theme;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The parts a notification is made of, shared by the island and the Notifications element. */
final class NoteArt {

    static final int SUB = 0xFFCDCDD3;
    private static final int OFF_TRACK = 0xFF56575E;

    private NoteArt() {}

    static float ease(float t) {
        float u = 1f - Math.clamp(t, 0f, 1f);
        return 1f - u * u * u;
    }

    /** Ease with a small overshoot. */
    static float pop(float t) {
        float u = Math.clamp(t, 0f, 1f) - 1f;
        return 1f + 2.4f * u * u * u + 1.4f * u * u;
    }

    /** Where the switch of a module note stands: it flips shortly after the note appears. */
    static float flip(Notifications.Note note) {
        float t = Math.clamp((note.elapsedMs() - 160f) / 280f, 0f, 1f);
        float e = t * t * (3f - 2f * t);
        return note.positive() ? e : 1f - e;
    }

    /** Follows the switch, so the colour of a module note changes together with it. */
    static int color(Notifications.Note note) {
        if (note.kind() != Notifications.Kind.MODULE) return note.color();
        return Theme.mix(0xFFA9AAB2, HudStyle.GREEN, flip(note));
    }

    static void toggle(GuiGraphicsExtractor ctx, float x, float cy, float w, float h, float on, float a) {
        float y = cy - h / 2f, pad = 1.1f, knob = h - pad * 2f;
        // the knob stretches while it travels, like on a phone
        float stretch = knob * 0.32f * (float) Math.sin(Math.PI * on);
        float kx = x + pad + (w - pad * 2f - knob - stretch) * on;
        RenderUtils.rounded(ctx, x, y, w, h, h / 2f, HudStyle.a(Theme.mix(OFF_TRACK, 0xFF34C759, on), a));
        RenderUtils.shadow(ctx, kx, y + pad + .4f, knob + stretch, knob, knob / 2f, 2, 0x000000, .22f * a);
        RenderUtils.rounded(ctx, kx, y + pad, knob + stretch, knob, knob / 2f, HudStyle.a(0xFFFFFFFF, a));
    }

    /** A circle that empties clockwise from the top as {@code left} goes from 1 to 0. */
    static void ring(GuiGraphicsExtractor ctx, float cx, float cy, float r, float width, float left, int color, float a) {
        RenderUtils.border(ctx, cx - r - width / 2f, cy - r - width / 2f, r * 2f + width, r * 2f + width, r + width / 2f,
                HudStyle.a(color, a * .2f), width);
        int steps = Math.max(1, (int) Math.ceil(30f * left));
        if (left <= .01f) return;
        float px = 0f, py = 0f;
        for (int i = 0; i <= steps; i++) {
            double angle = -Math.PI / 2 + Math.PI * 2 * (1f - left + left * i / steps);
            float x = cx + r * (float) Math.cos(angle), y = cy + r * (float) Math.sin(angle);
            if (i > 0) Sdf.line(ctx, px, py, x, y, width, HudStyle.a(color, a));
            px = x;
            py = y;
        }
    }

    static void gauge(GuiGraphicsExtractor ctx, float x, float cy, float w, float h, float value, int color, float a) {
        RenderUtils.rounded(ctx, x, cy - h / 2f, w, h, h / 2f, HudStyle.a(0x33FFFFFF, a));
        RenderUtils.rounded(ctx, x, cy - h / 2f, Math.max(h, w * value), h, h / 2f, HudStyle.a(color, a));
    }

    static String percent(Notifications.Note note) {
        return Math.round(note.value() * 100f) + "%";
    }

    static void icon(GuiGraphicsExtractor ctx, Notifications.Note note, float cx, float cy, float size, int color, float a) {
        float s = size * (.55f + .45f * pop(note.elapsedMs() / 320f));
        RenderUtils.lucide(ctx, note.icon(), cx, cy, s, HudStyle.a(color, a));
    }

    static void text(GuiGraphicsExtractor ctx, Msdf.Face face, String text, float x, float cy, float maxW, float em, int color, float a) {
        String fit = RenderUtils.clip(net.minecraft.client.Minecraft.getInstance().font, text, maxW, HudStyle.s(em));
        HudStyle.text(ctx, face, fit, x, cy, HudStyle.a(color, a), em);
    }
}
