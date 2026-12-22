package com.astravisuals.client.hud;

import com.astravisuals.client.gui.Msdf;
import com.astravisuals.client.gui.Theme;
import com.astravisuals.client.module.setting.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class SpotifyLyrics extends HudElement {
    private static final Lyrics.Highlight PREVIEW = new Lyrics.Highlight("Spotify Lyrics", 8, 14);
    private static final Msdf.Face FACE = Msdf.Face.MEDIUM;
    private Lyrics.Highlight last;
    private String left, focus, right;
    private long wordAt, lineAt;
    private float limit, size, prefix, active, full, vis, scroll;
    private long scrollAt, lastValid;
    private String previous, track;
    private float oldWidth, oldScroll, distance, progress;

    private void layout(long now) {
        float t = previous == null || !Theme.guiAnimations() ? 1f
                : Math.clamp((now-lineAt)/340000000f, 0f, 1f);
        progress = t*t*(3f-2f*t);
        if (t >= 1f) previous = null;
        vis = oldWidth*(1-progress) + Math.min(full,limit)*progress;
        w = 16f + vis;
        h = 21f;
    }

    SpotifyLyrics(BooleanSetting visible) {
        super("spotifyLyrics", "Spotify Lyrics", visible, H.CENTER, V.BOTTOM, 0, 68, null);
    }

    @Override public void measure(Minecraft mc, boolean editor) {
        // Attached to the island: it draws the line there instead.
        Island island = HudManager.get().island();
        if (island.isShown() && island.lyricsMode() != Island.LYRICS_OFF) {
            w = h = 0;
            last = null;
            return;
        }
        MediaBridge media = MediaBridge.get();
        Lyrics lyrics = Lyrics.get();
        lyrics.enabled = Theme.lyrics();
        Lyrics.Highlight cue = lyrics.enabled && media.hasSession()
                ? lyrics.highlight(media.title(), media.artist(), media.position(), media.duration()) : null;
        long now = System.nanoTime();
        String key = media.title() + "\n" + media.artist();
        if (!key.equals(track)) { last = null; previous = null; track = key; }
        if (cue == null || cue.text().isBlank()) {
            if (lyrics.enabled && media.hasSession() && last != null && last != PREVIEW
                    && now-lastValid < 450000000L) { layout(now); return; }
            previous = null;
            if (!editor) { w = h = 0; last = null; return; }
            cue = PREVIEW;
        }
        if (cue != PREVIEW) lastValid = now;
        float max = Math.clamp((mc.getWindow().getGuiScaledWidth()-12f)/scale-16f, 20f, 300f);
        if (cue.equals(last) && max == limit) { layout(now); return; }
        wordAt = now;
        boolean newLine = last == null || !last.text().equals(cue.text()) || max != limit;
        if (newLine) {
            previous = last != null && last != PREVIEW && cue != PREVIEW && max == limit
                    ? last.text() : null;
            oldWidth = vis;
            oldScroll = scroll;
            distance = full - oldScroll + 9f;
            lineAt = wordAt;
            scroll = 0f;
            scrollAt = wordAt;
        }
        last = cue;
        limit = max;
        String line = cue.text();
        int a = cue.start(), b = cue.end();
        size = 8f;
        left = line.substring(0,a);
        focus = line.substring(a,b);
        right = line.substring(b);
        prefix = HudStyle.width(FACE,left,size);
        active = HudStyle.width(FACE,focus,size);
        full = prefix + active + HudStyle.width(FACE,right,size);
        layout(now);
    }

    @Override public void draw(GuiGraphicsExtractor ctx,float x,float y,float alpha,float dt,boolean editor) {
        if (last == null) return;
        long now = System.nanoTime();
        float pulse = Theme.guiAnimations() ? Math.min(1,(now-wordAt)/220000000f) : 1;
        HudStyle.panel(ctx,x,y,w,h,alpha);
        float cy = y+h/2;
        float target = full > vis ? Math.clamp(prefix + active/2f - vis*.4f, 0f, full - vis) : 0f;
        float step = Math.min(.1f, (now-scrollAt)/1e9f);
        scrollAt = now;
        scroll = Theme.guiAnimations() ? scroll + (target-scroll)*(1f-(float)Math.exp(-step*7f)) : target;
        int dim = HudStyle.a(HudStyle.MUTED,alpha*.88f);
        int bright = HudStyle.a(Theme.isMono() ? HudStyle.INK : Theme.accent(),alpha);
        boolean clip = previous != null || full > vis + .5f;
        if (clip) ctx.enableScissor(Math.round(x+8), Math.round(y-4), Math.round(x+8+vis), Math.round(y+h+4));
        float tx = x+8-scroll;
        if (previous != null) {
            float shift = (distance + scroll)*progress;
            HudStyle.text(ctx,FACE,previous,x+8-oldScroll-shift,cy,dim,size);
            tx = x+8+distance-shift;
        }
        HudStyle.text(ctx,FACE,left,tx,cy,dim,size);
        HudStyle.text(ctx,FACE,focus,tx+prefix,cy-1.6f*(float)Math.sin(Math.PI*pulse),bright,size);
        HudStyle.text(ctx,FACE,right,tx+prefix+active,cy,dim,size);
        if (clip) ctx.disableScissor();
    }
}
