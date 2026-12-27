package com.ghostvisuals.client.gui;

import com.ghostvisuals.client.Lang;

import com.ghostvisuals.client.module.modules.visuals.GlassOptics;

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

    private static final String[] BACKGROUNDS = {"Solid", "Blur", "Liquid Glass"};
    private static final String[] ROWS = {"Animations", "Toggle sound", "Song lyrics", "Discord status", "Main menu"};

    // the second page: where things sit in the menu
    private static final float TAB_W = 68f, TAB_H = 26f, TAB_Y = 17f;
    private static final String[] TABS = {"Look", "Layout"};
    private static final float BAR_Y = 80f, NAMES_Y = 114f, COLS_Y = 170f, START_Y = 230f, CORNERS_Y = 297f, DIM_Y = 343f, LANG_Y = 388f, UPDATE_Y = 426f;
    private static final String[] BARS = {"Bottom", "Top", "Left", "Right"}, COLUMNS = {"2", "3", "4"},
            PAGES = {"Home", "All modules", "Last page"};
    private static final String[] LANGUAGES = {"English", "Polski"};
    private static final int CORNERS = 100, DIM = 101;
    private int tab;
    private long sectionNanos;
    private final Animation tabPos = new Animation(0f);
    private final Animation barPos = new Animation(Theme.bar()), columnPos = new Animation(Theme.columns() - 2),
            pagePos = new Animation(Theme.startPage()), namesKnob = new Animation(Theme.barNames() ? 1f : 0f),
            languagePos = new Animation(com.ghostvisuals.client.Lang.polish() ? 1f : 0f),
            updateKnob = new Animation(com.ghostvisuals.client.update.Updater.isOn() ? 1f : 0f);

    private float tabsX() { return x + W - PAD - 34f - TAB_W * 2f; }

    private float progress;
    private long frameNanos;
    private float zoom = 1f, pivotX, pivotY;
    private static final float HUE_INSET = 5f;

    private float localX(float mx) { return pivotX + (mx-pivotX)/zoom; }
    private float localY(float my) { return pivotY + (my-pivotY)/zoom; }

    private static final float[] EDGES = {0, 88, 172, 294};
    private final Animation segment = new Animation(EDGES[Theme.background()]);
    private final Animation selectionWidth = new Animation(EDGES[Theme.background()+1]-EDGES[Theme.background()]);
    private float opticsX() { return x - W - 12; }
    private final Animation[] knobs = {new Animation(0f), new Animation(0f), new Animation(0f), new Animation(0f), new Animation(0f)};
    private final Animation[] swatches = new Animation[Theme.PRESETS.length];
    private final Animation closeHover = new Animation(0f);
    private final Animation resetHover = new Animation(0f);

    private boolean open;
    private long openedNanos;
    private int dragging = -1; // 0 hue, 1 volume, 2 interface scale, 3 and up glass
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
        openedNanos = sectionNanos = frameNanos = System.nanoTime();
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
        if (com.ghostvisuals.client.config.ConfigManager.isAutoSave()) com.ghostvisuals.client.config.ConfigManager.save();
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
        if (Theme.background() != 0) RenderUtils.shadow(ctx, x, y, W, h, 22f, 34, 0x000000, 0.6f * a);
        com.ghostvisuals.client.hud.HudStyle.surface(ctx, x, y, W, h, 22f, 0xF7131316, a);

        float e = entrance(0);
        float al = a * e;
        float ox = (1f - e) * 26f;
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, Lang.t("Appearance"), x + PAD + ox, y + 30f, col(INK, al), 19f / 11f);
        float cx = x + W - PAD - 8f, cy = y + 30f;
        float hv = closeHover.update(over(mx, my, x + W - PAD - 22f, y + 16f, 28f, 28f) ? 1f : 0f, dt, 22f);
        RenderUtils.dot(ctx, cx, cy, 13f, col(Theme.mix(0x14FFFFFF, 0x30FFFFFF, hv), al));
        RenderUtils.lucide(ctx, Msdf.CROSS, cx, cy, 13f, col(INK, al));

        // ── pages ──
        float tx0 = tabsX() + ox, at = tabPos.update(tab, dt, 20f);
        if (Theme.background() == 0) {
            Glass.solidCard(ctx, tx0, y + TAB_Y, TAB_W * 2f, TAB_H, TAB_H / 2f, 0f, 0f, al);
        } else {
            RenderUtils.rounded(ctx, tx0, y + TAB_Y, TAB_W * 2f, TAB_H, TAB_H / 2f, col(0x20FFFFFF, al));
        }
        RenderUtils.rounded(ctx, tx0 + 2f + at * TAB_W, y + TAB_Y + 2f, TAB_W - 4f, TAB_H - 4f, TAB_H / 2f - 2f, col(Theme.highlight(), al));
        for (int i = 0; i < 2; i++) {
            float near = clamp(1f - Math.abs(at - i));
            RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, Lang.t(TABS[i]), tx0 + TAB_W * (i + 0.5f), y + TAB_Y + TAB_H / 2f,
                    col(Theme.mix(INK, Theme.isMono() ? 0xFF101012 : Theme.onAccent(), near), al), 11.5f / 11f);
        }
        if (tab == 1) layoutPage(ctx, a, dt);
        else lookPage(ctx, a, dt, mx, my);

        e = section(9);
        al = a * e;
        ox = (1f - e) * 26f;
        float rv = resetHover.update(over(mx, my, x + PAD, y + RESET_Y, trackW(), RESET_H) ? 1f : 0f, dt, 22f);
        if (Theme.background() == 0) {
            Glass.solidCard(ctx, trackX() + ox, y + RESET_Y, trackW(), RESET_H, RESET_H / 2f, rv, 0f, al);
        } else {
            RenderUtils.rounded(ctx, trackX() + ox, y + RESET_Y, trackW(), RESET_H, RESET_H / 2f,
                    col(Theme.mix(0x12FFFFFF, 0x26FFFFFF, rv), al));
        }
        RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, Lang.t("Restore default look"), x + W / 2f + ox, y + RESET_Y + RESET_H / 2f,
                col(INK, al), 12f / 11f);
        pose.popMatrix();
    }

    private void layoutPage(GuiGraphicsExtractor ctx, float a, float dt) {
        float e = section(1), al = a * e, ox = (1f - e) * 26f;
        label(ctx, Lang.t("Category bar"), y + BAR_Y - 14f, ox, al);
        choice(ctx, BARS, barPos.update(Theme.bar(), dt, 20f), y + BAR_Y, ox, al);
        e = section(2);
        al = a * e;
        ox = (1f - e) * 26f;
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, Lang.t("Names under icons"), trackX() + ox, y + NAMES_Y + ROW_H / 2f, col(INK, al), 12.5f / 11f);
        toggle(ctx, namesKnob.update(Theme.barNames() ? 1f : 0f, dt, 18f), y + NAMES_Y + ROW_H / 2f, ox, al);
        e = section(3);
        al = a * e;
        ox = (1f - e) * 26f;
        label(ctx, Lang.t("Module cards in a row"), y + COLS_Y - 14f, ox, al);
        choice(ctx, COLUMNS, columnPos.update(Theme.columns() - 2, dt, 20f), y + COLS_Y, ox, al);
        e = section(4);
        al = a * e;
        ox = (1f - e) * 26f;
        label(ctx, Lang.t("Open the menu on"), y + START_Y - 14f, ox, al);
        choice(ctx, PAGES, pagePos.update(Theme.startPage(), dt, 20f), y + START_Y, ox, al);
        e = section(5);
        al = a * e;
        ox = (1f - e) * 26f;
        label(ctx, Lang.t("Rounded corners"), y + CORNERS_Y - 16f, ox, al);
        value(ctx, Theme.corners() + "%", y + CORNERS_Y - 16f, ox, al);
        slider(ctx, y + CORNERS_Y, Theme.corners() / 100f, ox, al);
        e = section(6);
        al = a * e;
        ox = (1f - e) * 26f;
        label(ctx, Lang.t("Darken the game behind"), y + DIM_Y - 16f, ox, al);
        value(ctx, Theme.dim() + "%", y + DIM_Y - 16f, ox, al);
        slider(ctx, y + DIM_Y, Theme.dim() / 100f, ox, al);
        e = section(7);
        al = a * e;
        ox = (1f - e) * 26f;
        label(ctx, Lang.t("Language"), y + LANG_Y - 14f, ox, al);
        choice(ctx, LANGUAGES, languagePos.update(com.ghostvisuals.client.Lang.polish() ? 1f : 0f, dt, 20f), y + LANG_Y, ox, al);
        e = section(8);
        al = a * e;
        ox = (1f - e) * 26f;
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, Lang.t("Ask about new versions"), trackX() + ox, y + UPDATE_Y + ROW_H / 2f, col(INK, al), 12.5f / 11f);
        toggle(ctx, updateKnob.update(com.ghostvisuals.client.update.Updater.isOn() ? 1f : 0f, dt, 18f), y + UPDATE_Y + ROW_H / 2f, ox, al);
    }

    /** A row of equal choices with a pill on the picked one. */
    private void choice(GuiGraphicsExtractor ctx, String[] names, float pos, float cy, float ox, float a) {
        float each = (trackW() - 6f) / names.length, start = trackX() + ox + 3f;
        if (Theme.background() == 0) {
            Glass.solidCard(ctx, start - 3f, cy, trackW(), SEG_H, 15f, 0f, 0f, a);
        } else {
            RenderUtils.rounded(ctx, start - 3f, cy, trackW(), SEG_H, 15f, col(0x20FFFFFF, a));
        }
        RenderUtils.rounded(ctx, start + pos * each, cy + 3f, each, 24f, 12f, col(Theme.highlight(), a));
        for (int i = 0; i < names.length; i++) {
            int ink = Theme.mix(INK, Theme.isMono() ? 0xFF101012 : Theme.onAccent(), clamp(1f - Math.abs(pos - i)));
            RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, Lang.t(names[i]), start + each * (i + 0.5f), cy + 15f, col(ink, a), 1f);
        }
    }

    private int choiceAt(String[] names, float mx) {
        return Math.max(0, Math.min(names.length - 1, (int) ((mx - trackX() - 3f) / ((trackW() - 6f) / names.length))));
    }

    private void toggle(GuiGraphicsExtractor ctx, float t, float mid, float ox, float a) {
        float tx = x + W - PAD - 36f + ox;
        RenderUtils.rounded(ctx, tx, mid - 10f, 36f, 20f, 10f, col(Theme.mix(0x3DFFFFFF, Theme.highlight(), t), a));
        int dot = Theme.mix(INK, Theme.isMono() ? 0xFF171717 : Theme.onAccent(), t);
        RenderUtils.dot(ctx, tx + 10f + 16f * t, mid, 7.5f, col(dot, a));
    }

    private void lookPage(GuiGraphicsExtractor ctx, float a, float dt, float mx, float my) {
        float e, al, ox;
        // ── accent colour ──
        e = section(1);
        al = a * e;
        ox = (1f - e) * 26f;
        label(ctx, Lang.t("Accent color"), y + 68f, ox, al);
        value(ctx, accentName(), y + 68f, ox, al);
        for (int i = 0; i < Theme.PRESETS.length; i++) {
            Theme.Preset preset = Theme.PRESETS[i];
            float sx = swatchCx(i), sy = swatchCy(i);
            boolean current = isCurrent(preset);
            boolean hover = Math.abs(mx - sx) <= SWATCH_R + 4f && Math.abs(my - sy) <= SWATCH_R + 4f;
            float t = swatches[i].update(current ? 1f : hover ? 0.45f : 0f, dt, 18f);
            float pop = a * Animation.easeOutCubic(clamp((sinceSection() - 65f - i * 21f) / 250f));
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
        float reveal = section(2);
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

        e = section(2);
        al = a * e;
        ox = (1f - e) * 26f;
        label(ctx, Lang.t("Background"), y + SEG_Y - 14f, ox, al);
        int mode = Theme.background();
        float pos = segment.update(EDGES[mode], dt, 20f);
        float width = selectionWidth.update(EDGES[mode+1]-EDGES[mode],dt,20f);
        float start = trackX()+ox+3;
        if (Theme.background() == 0) {
            Glass.solidCard(ctx, start-3, y+SEG_Y, trackW(), SEG_H, 15f, 0f, 0f, al);
        } else {
            RenderUtils.rounded(ctx,start-3,y+SEG_Y,trackW(),SEG_H,15,col(0x20FFFFFF,al));
        }
        RenderUtils.rounded(ctx,start+pos,y+SEG_Y+3,width,24,12,col(Theme.highlight(),al));
        for (int i=0;i<BACKGROUNDS.length;i++) {
            float mid=(EDGES[i]+EDGES[i+1])/2;
            float on=clamp((width/2-Math.abs(mid-pos-width/2))/12);
            int ink=Theme.mix(INK,Theme.isMono()?0xFF101012:Theme.onAccent(),on);
            RenderUtils.textCenteredX(ctx,Msdf.Face.MEDIUM,Lang.t(BACKGROUNDS[i]),start+mid,y+SEG_Y+15,col(ink,al),1f);
        }
        if (Theme.isGlass()) {
            float gx=opticsX(), gy=y+SEG_Y-18;
            com.ghostvisuals.client.hud.HudStyle.surface(ctx,gx,gy,W,294,22,0xF7131316,al);
            RenderUtils.rounded(ctx,gx,gy,W,294,22,col(0x58050810,al));
            RenderUtils.lucide(ctx,Msdf.SPARKLES,gx+30,gy+27,17,col(Theme.highlight(),al));
            RenderUtils.textCentered(ctx,Msdf.Face.MEDIUM,"Liquid Glass",gx+48,gy+27,col(INK,al),1.42f);
            RenderUtils.lucide(ctx,Msdf.RESET,gx+W-30,gy+27,16,col(INK,al));
            for(int i=0;i<GlassOptics.current.controls.size();i++) {
                var control=GlassOptics.current.controls.get(i);
                float rowY=gy+79+i*48;
                RenderUtils.textCentered(ctx,Msdf.Face.MEDIUM,Lang.t(control.getName()),gx+PAD,rowY-17,col(INK,al),1.08f);
                RenderUtils.textRight(ctx,Msdf.Face.MEDIUM,control.display(),gx+W-PAD,rowY-17,col(INK,al),1.08f);
                slider(ctx,rowY,control.percent(),gx-x,al);
            }
        }
        e = section(3);
        al = a * e;
        ox = (1f - e) * 26f;
        float scale = pendingScale >= 0f ? pendingScale : Theme.guiScale();
        label(ctx, Lang.t("Interface scale"), y + SCALE_Y - 16f, ox, al);
        value(ctx, Math.round(scale * 100f) + "%", y + SCALE_Y - 16f, ox, al);
        slider(ctx, y + SCALE_Y, (scale - 0.7f) / 0.6f, ox, al);
        label(ctx, Lang.t("Game volume"), y + VOL_Y - 16f, ox, al);
        value(ctx, Math.round(volume * 100f) + "%", y + VOL_Y - 16f, ox, al);
        slider(ctx, y + VOL_Y, volume, ox, al);

        // ── switches ──
        boolean[] on = {Theme.guiAnimations(), Theme.toggleSounds(), Theme.lyrics(), Theme.discordStatus(), MenuOptions.enabled()};
        for (int i = 0; i < ROWS.length; i++) {
            e = section(4 + i);
            al = a * e;
            ox = (1f - e) * 26f;
            float ry = y + ROW_Y + i * ROW_H;
            float mid = ry + ROW_H / 2f;
            RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, Lang.t(ROWS[i]), trackX() + ox, i == 2 ? mid - 5f : mid, col(INK, al), 12.5f / 11f);
            if (i == 2) {
                RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, Lang.t("Title and artist are sent to lrclib.net"),
                        trackX() + ox, mid + 10f, col(MUTED, al), 9.5f / 11f);
            }
            float t = knobs[i].update(on[i] ? 1f : 0f, dt, 18f);
            toggle(ctx, t, mid, ox, al);
        }
    }

    private float since() {
        return Theme.guiAnimations() ? (System.nanoTime() - openedNanos) / 1_000_000f : 10_000f;
    }

    private float sinceSection() {
        return Theme.guiAnimations() ? (System.nanoTime() - sectionNanos) / 1_000_000f : 10_000f;
    }

    /** 0..1 eased entrance of the n-th part of the sheet; the parts of a page start again when it is picked. */
    private float entrance(int n) {
        return eased(since(), n);
    }

    private float section(int n) {
        return eased(sinceSection(), n);
    }

    private static float eased(float since, int n) {
        float t = clamp((since - 40f - n * 38f) / 300f);
        float u = 1f - t;
        return 1f - u * u * u;
    }

    private static String accentName() {
        if (Theme.isMono()) return Lang.t("Default");
        for (Theme.Preset preset : Theme.PRESETS) {
            if (isCurrent(preset)) return Lang.t(preset.name());
        }
        return Lang.t("Custom");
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
        if (Theme.background() != 0) RenderUtils.shadow(ctx, cx - 8f, cy - 8f, 16f, 16f, 8f, 6, 0x000000, 0.5f * a);
        RenderUtils.dot(ctx, cx, cy, 8f, col(0xFFFFFFFF, a));
        RenderUtils.dot(ctx, cx, cy, 5.5f, col(color, a));
    }

    public boolean mouseClicked(float mx, float my) {
        float screenX = mx;
        mx = localX(mx);
        my = localY(my);
        if (open && tab == 0 && Theme.isGlass() && over(mx,my,opticsX(),y+SEG_Y-18,W,294)) {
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
        if (over(mx, my, tabsX(), y + TAB_Y, TAB_W * 2f, TAB_H)) {
            int page = mx < tabsX() + TAB_W ? 0 : 1;
            if (page != tab) sectionNanos = System.nanoTime();
            tab = page;
            return true;
        }
        if (over(mx, my, trackX(), y + RESET_Y, trackW(), RESET_H)) {
            restore();
            return true;
        }
        if (tab == 1) {
            layoutClick(mx, my, screenX);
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
            while(mode<BACKGROUNDS.length-1 && mx-trackX()-3>=EDGES[mode+1]) mode++;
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
        return true;
    }

    private void layoutClick(float mx, float my, float screenX) {
        if (over(mx, my, trackX(), y + BAR_Y, trackW(), SEG_H)) Theme.setBar(choiceAt(BARS, mx));
        else if (over(mx, my, trackX(), y + NAMES_Y, trackW(), ROW_H)) Theme.setBarNames(!Theme.barNames());
        else if (over(mx, my, trackX(), y + COLS_Y, trackW(), SEG_H)) Theme.setColumns(2 + choiceAt(COLUMNS, mx));
        else if (over(mx, my, trackX(), y + START_Y, trackW(), SEG_H)) Theme.setStartPage(choiceAt(PAGES, mx));
        else if (over(mx, my, trackX(), y + LANG_Y, trackW(), SEG_H)) com.ghostvisuals.client.Lang.setPolish(choiceAt(LANGUAGES, mx) == 1);
        else if (over(mx, my, trackX(), y + UPDATE_Y, trackW(), ROW_H)) com.ghostvisuals.client.update.Updater.setOn(!com.ghostvisuals.client.update.Updater.isOn());
        else if (mx >= trackX() - 8f && mx <= trackX() + trackW() + 8f) {
            if (Math.abs(my - y - CORNERS_Y) <= 11f) dragging = CORNERS;
            else if (Math.abs(my - y - DIM_Y) <= 11f) dragging = DIM;
            if (dragging >= 0) mouseDragged(screenX);
        }
    }

    private static void restore() {
        Theme.setAccentHue(-1f);
        Theme.setBackground(2);
        GlassOptics.current.reset();
        Theme.setGuiScale(1f);
        Theme.setGuiAnimations(true);
        Theme.setToggleSounds(true);
        Theme.setLyrics(true);
        Theme.setDiscordStatus(true);
        MenuOptions.setEnabled(true);
        Theme.resetLayout();
    }

    public boolean mouseDragged(float mx) {
        if (!open || dragging < 0) return false;
        mx = localX(mx);
        if (dragging >= CORNERS) {
            int percent = Math.round(clamp((mx - trackX()) / trackW()) * 100f);
            if (dragging == CORNERS) Theme.setCorners(percent);
            else Theme.setDim(percent);
            return true;
        }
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
