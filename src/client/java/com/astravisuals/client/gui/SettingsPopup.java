package com.astravisuals.client.gui;

import com.astravisuals.client.module.modules.visuals.GlassOptics;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.sounds.SoundSource;

/**
 * Appearance sheet: slides in from the right with a spring, its sections follow one after another.
 * The default look (white accent, liquid glass) stays the default and can always be restored.
 */
public class SettingsPopup {
    private static final float W = 344f;
    private static final float PAD = 22f;

    private static final int INK = 0xFFFAFAFA;
    private static final int MUTED = 0xFF9A9DA5;
    private static final int TRACK = 0x2EFFFFFF;

    private static final float SWATCH_Y = 98f, SWATCH_STEP_Y = 36f, SWATCH_R = 13f;
    private static final float HUE_Y = 160f;
    private static final float SEG_Y = 206f, SEG_H = 30f;
    private static final float SCALE_Y = 270f;
    private static final float VOL_Y = 318f;
    private static final float ROW_Y = 340f, ROW_H = 28f;
    private static final float RESET_Y = 482f, RESET_H = 34f;

    private static final String[] BACKGROUNDS = {"Solid", "Blur", "Liquid Glass", "Liquid Glass 2.0"};
    private static final String[] ROWS = {"Animations", "Toggle sound", "Song lyrics", "Discord status", "Main menu"};

    private float progress;
    private long frameNanos;
    private float zoom = 1f, pivotX, pivotY;
    private static final float HUE_INSET = 5f;

    private float localX(float mx) { return pivotX + (mx-pivotX)/zoom; }
    private float localY(float my) { return pivotY + (my-pivotY)/zoom; }

    private static final float[] EDGES = {0, 52, 100, 185, 294};
    private final Animation segment = new Animation(EDGES[Theme.background()]);
    private final Animation selectionWidth = new Animation(EDGES[Theme.background()+1]-EDGES[Theme.background()]);
    private float opticsX() { return x - W - 12; }
    private final Animation[] knobs = {new Animation(0f), new Animation(0f), new Animation(0f), new Animation(0f), new Animation(0f)};
    private final Animation[] swatches = new Animation[Theme.PRESETS.length];
    private final Animation closeHover = new Animation(0f);
    private final Animation resetHover = new Animation(0f);

    private boolean open;
    private long openedNanos;
    private int dragging = -1; // 0 hue, 1 volume, 2 interface scale
    private float pendingScale = -1f;
    private float volume = 1f;

    private float x, y, h;

    public SettingsPopup() {
        for (int i = 0; i < swatches.length; i++) swatches[i] = new Animation(0f);
    }

    public boolean isOpen() {
        return open;
    }

    public void toggle() {
        if (open) {
            close();
            return;
        }
        open = true;
        openedNanos = frameNanos = System.nanoTime();
        Minecraft mc = Minecraft.getInstance();
        if (mc.options != null) {
            volume = (float) (double) mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).get();
        }
    }

    public void close() {
        if (!open) return;
        mouseReleased();
        open = false;
        frameNanos = System.nanoTime();
        if (com.astravisuals.client.config.ConfigManager.isAutoSave()) com.astravisuals.client.config.ConfigManager.save();
    }

    private float trackX() {
        return x + PAD;
    }

    private float trackW() {
        return W - PAD * 2f;
    }

    private float swatchCx(int i) {
        return trackX() + SWATCH_R + 4f + (trackW() - SWATCH_R * 2f - 8f) * (i % 5) / 4f;
    }

    private float swatchCy(int i) {
        return y + SWATCH_Y + (i / 5) * SWATCH_STEP_Y;
    }

    private static boolean isCurrent(Theme.Preset preset) {
        if (preset.hue() < 0f) return Theme.isMono();
        return !Theme.isMono() && Math.abs(preset.hue() - Theme.getAccentHue()) < 2f;
    }

    /** @param winW and winH size of the window the sheet slides over */
    public void render(GuiGraphicsExtractor ctx, float winW, float winH, float winRadius, float dt, float mx, float my) {
        long now = System.nanoTime();
        float elapsed = Math.clamp((now-frameNanos)*1e-9f,0f,.05f);
        frameNanos = now;
        progress = Theme.guiAnimations() ? clamp(progress + elapsed*(open ? 1f/.42f : -1f/.25f))
                : (open ? 1f : 0f);
        float a = clamp(progress*1.65f);
        x = winW - W - 12f;
        y = 12f;
        h = winH - 24f;
        if (a < 0.02f) return;

        RenderUtils.rounded(ctx, 0f, 0f, winW, winH, winRadius, Theme.mulAlpha(0x8A000000, a));

        // Grow from the bottom right and settle just inside the window.
        float u = 1f-progress;
        zoom = 1f + .42f*u*u*(1.55f-2.55f*u);
        pivotX = x + W;
        pivotY = y + h;
        mx = localX(mx);
        my = localY(my);
        var pose = ctx.pose();
        pose.pushMatrix();
        pose.translate(pivotX,pivotY);
        pose.scale(zoom,zoom);
        pose.translate(-pivotX,-pivotY);
        RenderUtils.shadow(ctx, x, y, W, h, 22f, 34, 0x000000, 0.6f * a);
        com.astravisuals.client.hud.HudStyle.surface(ctx, x, y, W, h, 22f, 0xF7131316, a);

        float e = entrance(0);
        float al = a * e;
        float ox = (1f - e) * 26f;
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, "Appearance", x + PAD + ox, y + 30f, col(INK, al), 19f / 11f);
        float cx = x + W - PAD - 8f, cy = y + 30f;
        float hv = closeHover.update(over(mx, my, x + W - PAD - 22f, y + 16f, 28f, 28f) ? 1f : 0f, dt, 22f);
        RenderUtils.dot(ctx, cx, cy, 13f, col(Theme.mix(0x14FFFFFF, 0x30FFFFFF, hv), al));
        RenderUtils.lucide(ctx, Msdf.CROSS, cx, cy, 13f, col(INK, al));

        // ── accent colour ──
        e = entrance(1);
        al = a * e;
        ox = (1f - e) * 26f;
        label(ctx, "Accent color", y + 68f, ox, al);
        value(ctx, accentName(), y + 68f, ox, al);
        for (int i = 0; i < Theme.PRESETS.length; i++) {
            Theme.Preset preset = Theme.PRESETS[i];
            float sx = swatchCx(i), sy = swatchCy(i);
            boolean current = isCurrent(preset);
            boolean hover = Math.abs(mx - sx) <= SWATCH_R + 4f && Math.abs(my - sy) <= SWATCH_R + 4f;
            float t = swatches[i].update(current ? 1f : hover ? 0.45f : 0f, dt, 18f);
            float pop = a * Animation.easeOutCubic(clamp((since() - 65f - i * 21f) / 250f));
            float r = SWATCH_R * (0.6f + 0.4f * pop) + t * 1.5f;
            RenderUtils.dot(ctx, sx + ox, sy, r, col(preset.color(), pop));
            if (current) {
                RenderUtils.lucide(ctx, Msdf.CHECK, sx + ox, sy, 14f, col(0xFF101012, pop * t));
            }
        }

        // hue
        float hy = y + HUE_Y;
        float left = trackX() + ox + HUE_INSET;
        float span = trackW() - 2f*HUE_INSET;
        float reveal = entrance(2);
        // Only the two external caps are round. Adjacent gradients share their boundary.
        RenderUtils.dot(ctx,left,hy,5f,col(Theme.hsl(0f,.72f,.65f),al*reveal));
        RenderUtils.dot(ctx,left+span,hy,5f,col(Theme.hsl(359f,.72f,.65f),al*reveal));
        for (int i=0; i<6; i++) {
            float lo = i*60f, hi = Math.min(359f,lo+60f);
            float x0 = left+span*lo/359f, x1 = left+span*hi/359f;
            Sdf.drawH(ctx,x0,hy-5f,x1-x0,10f,0f,
                    col(Theme.hsl(lo,.72f,.65f),al*reveal),col(Theme.hsl(hi,.72f,.65f),al*reveal));
        }
        if (!Theme.isMono()) knob(ctx,left+span*clamp(Theme.getAccentHue()/359f),hy,Theme.accent(),al*reveal);

        e = entrance(2);
        al = a * e;
        ox = (1f - e) * 26f;
        label(ctx, "Background", y + SEG_Y - 14f, ox, al);
        int mode = Theme.background();
        float pos = segment.update(EDGES[mode], dt, 20f);
        float width = selectionWidth.update(EDGES[mode+1]-EDGES[mode],dt,20f);
        float start = trackX()+ox+3;
        RenderUtils.rounded(ctx,start-3,y+SEG_Y,trackW(),SEG_H,15,col(0x20FFFFFF,al));
        RenderUtils.rounded(ctx,start+pos,y+SEG_Y+3,width,24,12,col(Theme.highlight(),al));
        for (int i=0;i<BACKGROUNDS.length;i++) {
            float mid=(EDGES[i]+EDGES[i+1])/2;
            float on=clamp((width/2-Math.abs(mid-pos-width/2))/12);
            int ink=Theme.mix(INK,Theme.isMono()?0xFF101012:Theme.onAccent(),on);
            RenderUtils.textCenteredX(ctx,Msdf.Face.MEDIUM,BACKGROUNDS[i],start+mid,y+SEG_Y+15,col(ink,al),1f);
        }
        if (GlassOptics.active()) {
            float gx=opticsX(), gy=y+SEG_Y-18;
            com.astravisuals.client.hud.HudStyle.surface(ctx,gx,gy,W,294,22,0xF7131316,al);
            RenderUtils.rounded(ctx,gx,gy,W,294,22,col(0x58050810,al));
            RenderUtils.lucide(ctx,Msdf.SPARKLES,gx+30,gy+27,17,col(Theme.highlight(),al));
            RenderUtils.textCentered(ctx,Msdf.Face.MEDIUM,"Liquid Glass 2.0",gx+48,gy+27,col(INK,al),1.42f);
            RenderUtils.lucide(ctx,Msdf.RESET,gx+W-30,gy+27,16,col(INK,al));
            for(int i=0;i<GlassOptics.current.controls.size();i++) {
                var control=GlassOptics.current.controls.get(i);
                float rowY=gy+79+i*48;
                RenderUtils.textCentered(ctx,Msdf.Face.MEDIUM,control.getName(),gx+PAD,rowY-17,col(INK,al),1.08f);
                RenderUtils.textRight(ctx,Msdf.Face.MEDIUM,control.display(),gx+W-PAD,rowY-17,col(INK,al),1.08f);
                slider(ctx,rowY,control.percent(),gx-x,al);
            }
        }
        e = entrance(3);
        al = a * e;
        ox = (1f - e) * 26f;
        float scale = pendingScale >= 0f ? pendingScale : Theme.guiScale();
        label(ctx, "Interface scale", y + SCALE_Y - 16f, ox, al);
        value(ctx, Math.round(scale * 100f) + "%", y + SCALE_Y - 16f, ox, al);
        slider(ctx, y + SCALE_Y, (scale - 0.7f) / 0.6f, ox, al);
        label(ctx, "Game volume", y + VOL_Y - 16f, ox, al);
        value(ctx, Math.round(volume * 100f) + "%", y + VOL_Y - 16f, ox, al);
        slider(ctx, y + VOL_Y, volume, ox, al);

        // ── switches ──
        boolean[] on = {Theme.guiAnimations(), Theme.toggleSounds(), Theme.lyrics(), Theme.discordStatus(), MenuOptions.enabled()};
        for (int i = 0; i < ROWS.length; i++) {
            e = entrance(4 + i);
            al = a * e;
            ox = (1f - e) * 26f;
            float ry = y + ROW_Y + i * ROW_H;
            float mid = ry + ROW_H / 2f;
            RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, ROWS[i], trackX() + ox, i == 2 ? mid - 5f : mid, col(INK, al), 12.5f / 11f);
            if (i == 2) {
                RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, "Title and artist are sent to lrclib.net",
                        trackX() + ox, mid + 10f, col(MUTED, al), 9.5f / 11f);
            }
            float t = knobs[i].update(on[i] ? 1f : 0f, dt, 18f);
            float tx = x + W - PAD - 36f + ox;
            RenderUtils.rounded(ctx, tx, mid - 10f, 36f, 20f, 10f, col(Theme.mix(0x3DFFFFFF, Theme.highlight(), t), al));
            int dot = Theme.mix(INK, Theme.isMono() ? 0xFF171717 : Theme.onAccent(), t);
            RenderUtils.dot(ctx, tx + 10f + 16f * t, mid, 7.5f, col(dot, al));
        }

        e = entrance(9);
        al = a * e;
        ox = (1f - e) * 26f;
        float rv = resetHover.update(over(mx, my, x + PAD, y + RESET_Y, trackW(), RESET_H) ? 1f : 0f, dt, 22f);
        RenderUtils.rounded(ctx, trackX() + ox, y + RESET_Y, trackW(), RESET_H, RESET_H / 2f,
                col(Theme.mix(0x12FFFFFF, 0x26FFFFFF, rv), al));
        RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, "Restore default look", x + W / 2f + ox, y + RESET_Y + RESET_H / 2f,
                col(INK, al), 12f / 11f);
        pose.popMatrix();
    }

    private float since() {
        return Theme.guiAnimations() ? (System.nanoTime() - openedNanos) / 1_000_000f : 10_000f;
    }

    /** 0..1 eased entrance of the n-th section. */
    private float entrance(int n) {
        float t = clamp((since() - 40f - n * 38f) / 300f);
        float u = 1f - t;
        return 1f - u * u * u;
    }

    private static String accentName() {
        if (Theme.isMono()) return "Default";
        for (Theme.Preset preset : Theme.PRESETS) {
            if (isCurrent(preset)) return preset.name();
        }
        return "Custom";
    }

    private static float clamp(float v) {
        return Math.max(0f, Math.min(1f, v));
    }

    private static int col(int color, float a) {
        return Theme.mulAlpha(color, a);
    }

    private static boolean over(float mx, float my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private void label(GuiGraphicsExtractor ctx, String text, float cy, float ox, float a) {
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, text, x + PAD + ox, cy, col(MUTED, a), 11.5f / 11f);
    }

    private void value(GuiGraphicsExtractor ctx, String text, float cy, float ox, float a) {
        RenderUtils.textRight(ctx, Msdf.Face.MEDIUM, text, x + W - PAD + ox, cy, col(INK, a), 11.5f / 11f);
    }

    private void slider(GuiGraphicsExtractor ctx, float cy, float t, float ox, float a) {
        RenderUtils.rounded(ctx, trackX() + ox, cy - 2.5f, trackW(), 5f, 2.5f, col(TRACK, a));
        RenderUtils.rounded(ctx, trackX() + ox, cy - 2.5f, Math.max(5f, trackW() * t), 5f, 2.5f, col(Theme.highlight(), a));
        knob(ctx, trackX() + ox + trackW() * t, cy, 0xFFF4F4F6, a);
    }

    private static void knob(GuiGraphicsExtractor ctx, float cx, float cy, int color, float a) {
        RenderUtils.shadow(ctx, cx - 8f, cy - 8f, 16f, 16f, 8f, 6, 0x000000, 0.5f * a);
        RenderUtils.dot(ctx, cx, cy, 8f, col(0xFFFFFFFF, a));
        RenderUtils.dot(ctx, cx, cy, 5.5f, col(color, a));
    }

    public boolean mouseClicked(float mx, float my) {
        float screenX = mx;
        mx = localX(mx);
        my = localY(my);
        if (open && GlassOptics.active() && over(mx,my,opticsX(),y+SEG_Y-18,W,294)) {
            float gy=y+SEG_Y-18;
            if(over(mx,my,opticsX()+W-46,gy+11,32,32)) GlassOptics.current.reset();
            for(int i=0;i<GlassOptics.current.controls.size();i++) {
                if(over(mx,my,opticsX()+PAD-8,gy+67+i*48,trackW()+16,24)) {
                    dragging=3+i;
                    mouseDragged(screenX);
                    break;
                }
            }
            return true;
        }
        if (!open || mx < x || mx > x + W || my < y || my > y + h) return false;

        if (over(mx, my, x + W - PAD - 22f, y + 16f, 28f, 28f)) {
            close();
            return true;
        }
        for (int i = 0; i < Theme.PRESETS.length; i++) {
            if (Math.abs(mx - swatchCx(i)) <= SWATCH_R + 4f && Math.abs(my - swatchCy(i)) <= SWATCH_R + 4f) {
                Theme.setPreset(Theme.PRESETS[i]);
                return true;
            }
        }
        if (mx >= trackX() - 8f && mx <= trackX() + trackW() + 8f) {
            if (Math.abs(my - y - HUE_Y) <= 11f) {
                dragging = 0;
            } else if (Math.abs(my - y - VOL_Y) <= 11f) {
                dragging = 1;
            } else if (Math.abs(my - y - SCALE_Y) <= 11f) {
                dragging = 2;
            }
            if (dragging >= 0) {
                mouseDragged(screenX);
                return true;
            }
        }
        if (over(mx, my, trackX(), y + SEG_Y, trackW(), SEG_H)) {
            int mode=0;
            while(mode<3 && mx-trackX()-3>=EDGES[mode+1]) mode++;
            Theme.setBackground(mode);
            return true;
        }
        for (int i = 0; i < ROWS.length; i++) {
            if (over(mx, my, trackX(), y + ROW_Y + i * ROW_H, trackW(), ROW_H)) {
                if (i == 0) Theme.setGuiAnimations(!Theme.guiAnimations());
                else if (i == 1) Theme.setToggleSounds(!Theme.toggleSounds());
                else if (i == 2) Theme.setLyrics(!Theme.lyrics());
                else if (i == 3) Theme.setDiscordStatus(!Theme.discordStatus());
                else MenuOptions.setEnabled(!MenuOptions.enabled());
                return true;
            }
        }
        if (over(mx, my, trackX(), y + RESET_Y, trackW(), RESET_H)) {
            Theme.setAccentHue(-1f);
            Theme.setBackground(2);
            GlassOptics.current.reset();
            Theme.setGuiScale(1f);
            Theme.setGuiAnimations(true);
            Theme.setToggleSounds(true);
            Theme.setLyrics(true);
            Theme.setDiscordStatus(true);
            MenuOptions.setEnabled(true);
        }
        return true;
    }

    public boolean mouseDragged(float mx) {
        if (!open || dragging < 0) return false;
        mx = localX(mx);
        if (dragging >= 3) {
            GlassOptics.current.controls.get(dragging-3).setPercent(clamp((mx-opticsX()-PAD)/trackW()));
            return true;
        }
        float inset = dragging == 0 ? HUE_INSET : 0f;
        float t = clamp((mx - trackX() - inset) / (trackW() - 2f*inset));
        if (dragging == 0) {
            Theme.setAccentHue(t * 359f);
        } else if (dragging == 1) {
            volume = t;
            Minecraft mc = Minecraft.getInstance();
            if (mc.options != null) mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set((double) t);
        } else {
            // applied on release: rescaling the window under the cursor would make the slider jump
            pendingScale = Math.round((0.7f + 0.6f * t) * 20f) / 20f;
        }
        return true;
    }

    public void mouseReleased() {
        if (pendingScale >= 0f) Theme.setGuiScale(pendingScale);
        pendingScale = -1f;
        dragging = -1;
    }
}
