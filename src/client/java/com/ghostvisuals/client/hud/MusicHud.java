package com.ghostvisuals.client.hud;

import com.ghostvisuals.client.Lang;

import com.ghostvisuals.client.gui.ImgSdf;
import com.ghostvisuals.client.gui.Msdf;
import com.ghostvisuals.client.gui.RenderUtils;
import com.ghostvisuals.client.gui.Theme;
import com.ghostvisuals.client.module.setting.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/** Compact now-playing card: cover, title, elapsed time, progress and transport icons. No lyrics. */
final class MusicHud extends HudElement {
    private static final float CW = 150f, CH = 30f, ART = 22f;
    private final MediaBridge media = MediaBridge.get();
    private boolean started;
    private boolean fake;
    /** Top-left of the card as last drawn; the buttons are clickable only then. */
    private float cardX, cardY;
    private boolean drawn;

    MusicHud(BooleanSetting visible) {
        super("musichud", "Music", visible, H.LEFT, V.BOTTOM, 6, 6, null);
    }

    @Override public void measure(Minecraft mc, boolean editor) {
        w = h = 0;
        drawn = false;
        if (!started) { media.start(); started = true; }
        fake = !media.hasSession();
        if (fake && !editor) return;
        w = CW;
        h = CH;
    }

    @Override public void draw(GuiGraphicsExtractor ctx, float x, float y, float alpha, float dt, boolean editor) {
        cardX = x;
        cardY = y;
        drawn = !fake;
        HudStyle.panel(ctx, x, y, CW, CH, alpha);
        float ax = x + 4f, ay = y + (CH - ART) / 2f;
        int accent = Theme.accent();
        Identifier art = fake ? null : media.thumbnail();
        if (art != null) ImgSdf.draw(ctx, art, ax, ay, ART, ART, 5f, HudStyle.a(0xFFFFFFFF, alpha));
        else {
            RenderUtils.rounded(ctx, ax, ay, ART, ART, 5f, HudStyle.a(0x26FFFFFF, alpha));
            RenderUtils.lucide(ctx, Msdf.MUSIC, ax + ART / 2f, ay + ART / 2f, 11f, HudStyle.a(accent, alpha));
        }
        float tx = ax + ART + 5f, right = x + CW - 5f;
        String title = fake ? Lang.t("Nothing playing") : media.title();
        if (title == null || title.isEmpty()) title = Lang.t("Unknown");
        float max = right - tx;
        title = RenderUtils.clip(null, title, max, HudStyle.s(HudStyle.ROW_EM));
        HudStyle.text(ctx, Msdf.Face.MEDIUM, title, tx, y + 7.5f, HudStyle.a(HudStyle.INK, alpha), HudStyle.ROW_EM);

        float pos = fake ? 0f : media.position(), dur = fake ? 0f : media.duration();
        float by = y + 14.5f;
        RenderUtils.rounded(ctx, tx, by, max, 2f, 1f, HudStyle.a(0x30FFFFFF, alpha));
        if (dur > 0f) {
            float f = Math.max(0f, Math.min(1f, pos / dur));
            if (f > 0.01f) RenderUtils.rounded(ctx, tx, by, Math.max(2f, max * f), 2f, 1f, HudStyle.a(accent, alpha));
        }
        float cy = y + 23f;
        String t = time(pos) + (dur > 0f ? " / " + time(dur) : "");
        HudStyle.text(ctx, Msdf.Face.MEDIUM, t, tx, cy, HudStyle.a(HudStyle.MUTED, alpha), HudStyle.SMALL_EM);
        int ic = HudStyle.a(HudStyle.INK, alpha);
        float ix = right - 6f;
        RenderUtils.lucide(ctx, Msdf.NEXT, ix, cy, 7f, ic);
        RenderUtils.lucide(ctx, !fake && media.isPlaying() ? Msdf.PAUSE : Msdf.PLAY, ix - 11f, cy, 7.5f, ic);
        RenderUtils.lucide(ctx, Msdf.PREVIOUS, ix - 22f, cy, 7f, ic);
    }

    /** Previous / play-pause / next; coordinates are GUI-scaled screen pixels. */
    boolean click(float mx, float my) {
        if (!drawn) return false;
        float lx = (mx - cardX) / drawScale(), ly = (my - cardY) / drawScale();
        if (ly < 17f || ly > CH) return false;
        // icon centres sit at 6, 17 and 28 px from the right edge of the text column
        float fromRight = CW - 5f - lx;
        if (fromRight < .5f || fromRight >= 33.5f) return false;
        if (fromRight < 11.5f) media.next();
        else if (fromRight < 22.5f) media.toggle();
        else media.previous();
        return true;
    }

    private static String time(float seconds) {
        int total = (int) seconds;
        return total / 60 + ":" + (total % 60 < 10 ? "0" : "") + total % 60;
    }
}
