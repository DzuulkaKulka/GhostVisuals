package com.ghostvisuals.client.hud;

import com.ghostvisuals.client.Lang;

import com.ghostvisuals.client.gui.Msdf;
import com.ghostvisuals.client.gui.Theme;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** The current lyric line inside the island: the sung word lights up, lines roll upwards. */
final class LyricTicker {
    private static final Lyrics.Highlight PREVIEW = new Lyrics.Highlight("Lyrics show up here", 7, 11);
    private static Lyrics.Highlight previewPl;
    private static final Msdf.Face FACE = Msdf.Face.MEDIUM;
    private Lyrics.Highlight cue;
    private String previous;
    private long changedAt, seenAt, scrollAt;
    private float scroll;

    void update(boolean wanted, boolean editor, long now) {
        Lyrics.Highlight next = null;
        if (wanted) {
            MediaBridge media = MediaBridge.get();
            Lyrics lyrics = Lyrics.get();
            lyrics.enabled = Theme.lyrics();
            if (lyrics.enabled && media.hasSession())
                next = lyrics.highlight(media.title(), media.artist(), media.position(), media.duration());
            if (next != null && next.text().isBlank()) next = null;
            if (next != null) seenAt = now;
            // short gaps between lines keep the last one, so the island does not twitch
            else if (media.hasSession() && cue != null && cue != PREVIEW && cue != previewPl && now - seenAt < 700_000_000L) next = cue;
            if (next == null && editor) {
                if (Lang.polish() && previewPl == null) previewPl = new Lyrics.Highlight(Lang.t("Lyrics show up here"), 14, 19);
                next = Lang.polish() ? previewPl : PREVIEW;
            }
        }
        if (next == null) {
            cue = null;
            previous = null;
            return;
        }
        if (cue == null || !cue.text().equals(next.text())) {
            previous = cue == null ? null : cue.text();
            changedAt = now;
            scroll = 0f;
        }
        cue = next;
    }

    boolean has() {
        return cue != null;
    }

    float width(float em) {
        return cue == null ? 0f : HudStyle.width(FACE, cue.text(), em);
    }

    /** Draws inside {@code room} pixels starting at {@code x}, or centred on it. */
    void draw(GuiGraphicsExtractor ctx, float x, float cy, float room, float em, boolean centred, float alpha) {
        if (cue == null || alpha <= .02f || room <= 4f) return;
        long now = System.nanoTime();
        float t = previous == null || !Theme.guiAnimations() ? 1f : Math.clamp((now - changedAt) / 260_000_000f, 0f, 1f);
        float k = t * t * (3f - 2f * t);
        String line = cue.text();
        int a = cue.start(), b = cue.end();
        float prefix = HudStyle.width(FACE, line.substring(0, a), em);
        float active = HudStyle.width(FACE, line.substring(a, b), em);
        float full = HudStyle.width(FACE, line, em);
        float left = centred ? x - room / 2f : x;
        float target = full > room ? Math.clamp(prefix + active / 2f - room * .4f, 0f, full - room) : 0f;
        float step = Math.min(.1f, (now - scrollAt) / 1e9f);
        scrollAt = now;
        scroll += (target - scroll) * (1f - (float) Math.exp(-step * 7f));
        float tx = centred && full <= room ? x - full / 2f : left - scroll;

        ctx.enableScissor((int) Math.floor(left - 1f), (int) Math.floor(cy - em * .75f),
                (int) Math.ceil(left + room + 1f), (int) Math.ceil(cy + em * .75f));
        if (t < 1f) {
            float old = HudStyle.width(FACE, previous, em);
            float ox = centred && old <= room ? x - old / 2f : left;
            HudStyle.text(ctx, FACE, previous, ox, cy - em * k, HudStyle.a(HudStyle.INK, alpha * (1f - k)), em);
        }
        float ty = cy + em * (1f - k);
        float fade = alpha * k;
        int sung = HudStyle.a(HudStyle.INK, fade), coming = HudStyle.a(HudStyle.MUTED, fade * .9f);
        int now_ = HudStyle.a(Theme.isMono() ? HudStyle.INK : Theme.accent(), fade);
        if (b <= a) {
            HudStyle.text(ctx, FACE, line, tx, ty, sung, em);
        } else {
            HudStyle.text(ctx, FACE, line.substring(0, a), tx, ty, sung, em);
            HudStyle.text(ctx, FACE, line.substring(a, b), tx + prefix, ty, now_, em);
            HudStyle.text(ctx, FACE, line.substring(b), tx + prefix + active, ty, coming, em);
        }
        ctx.disableScissor();
    }
}
