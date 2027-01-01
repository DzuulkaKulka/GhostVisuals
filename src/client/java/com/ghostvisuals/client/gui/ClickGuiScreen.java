package com.ghostvisuals.client.gui;

import com.ghostvisuals.client.Lang;

import com.ghostvisuals.client.config.ConfigManager;
import com.ghostvisuals.client.hud.Lyrics;
import com.ghostvisuals.client.hud.MediaBridge;
import com.ghostvisuals.client.hud.Spring;
import com.ghostvisuals.client.module.Category;
import com.ghostvisuals.client.module.Module;
import com.ghostvisuals.client.module.ModuleManager;
import com.ghostvisuals.client.module.setting.ActionSetting;
import com.ghostvisuals.client.module.setting.BindSetting;
import com.ghostvisuals.client.module.setting.BooleanSetting;
import com.ghostvisuals.client.module.setting.ColorSetting;
import com.ghostvisuals.client.module.setting.ModeSetting;
import com.ghostvisuals.client.module.modules.visuals.Sky;
import com.ghostvisuals.client.module.setting.NumberSetting;
import com.ghostvisuals.client.module.setting.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2fStack;
import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * GhostVisuals ClickGUI.
 */
public class ClickGuiScreen extends Screen {

    // ── Palette ───────────────────────────────────────────────────────
    private static final int LINE       = 0x14FFFFFF;
    private static final int LINE_HI    = 0x26FFFFFF;
    static final int INK        = 0xFFFAFAFA;
    static final int TEXT_2     = 0xFFD4D4D4;
    static final int MUTED      = 0xFFB4B4B4;
    private static final int TRACK_OFF  = 0x3DFFFFFF;

    // ── Layout (design units) ─────────────────────────────────────────
    static final float WIN_W = 1040f;
    private static final float WIN_H = 552f;
    static final float PAD = 32f;
    private static final float TOP_H = 146f;
    static final float LIST_TOP = 164f;
    static final float LIST_BOTTOM = WIN_H - 28f;
    private static final float GAP = 14f;
    private static final float CARD_H = 78f;
    private static final float ROW_STEP = 90f;
    private static final float CTRL_R = 8f;
    private static final float TOGGLE_W = 32f;
    private static final float TOGGLE_H = 18f;
    private static final float SEARCH_W = 218f;
    private static final float SEARCH_H = 36f;
    static final float gridX = PAD;
    static final float gridW = WIN_W - PAD * 2f;

    /** The category bar: how thick it is and how far from the window. */
    private static final float DOCK_H = 64f, DOCK_GAP = 16f, DOCK_ROOM = DOCK_GAP + DOCK_H;
    // the settings window of the module in expandedModule; sheetModule keeps drawing while it fades out
    private static final float SHEET_W = 440f, SHEET_HEAD = 76f, SHEET_PAD = 14f, TILE_PAD = 6f, TILE_GAP = 6f;
    private final Animation sheetA = new Animation(0f);
    private final Animation sheetScroll = new Animation(0f);
    private float sheetTarget;
    private Module sheetModule;

    // ── State ─────────────────────────────────────────────────────────
    private final SettingsPopup popup = new SettingsPopup();

    /** 0 = Home, 1 = All, 2.. = categories, then Cosmetics and Configs. */
    private int nav = 0;
    /** The page that was open last, for menus that open where they were left. */
    private static int lastNav;
    private boolean bindingGui;
    private boolean bindingEmote;
    private boolean bindingHud;
    private Module expandedModule;
    private Module bindingModule;
    /** The module action key waiting for a press. */
    private com.ghostvisuals.client.module.setting.KeySetting bindingKey;

    private String searchQuery = "";
    private boolean searchFocused;
    private float cursorBlink;

    private final Animation openA = new Animation(0f);
    final Animation scrollAnim = new Animation(0f);
    private final Animation searchAnim = new Animation(0f);
    private final Animation ctxA = new Animation(0f);
    private final Animation autoAnim = new Animation(ConfigManager.isAutoSave() ? 1f : 0f);
    float scrollTarget;
    private float maxScroll;

    private final Map<Module, Animation> hoverAnims = new IdentityHashMap<>();
    private final Map<Module, Animation> toggleAnims = new IdentityHashMap<>();
    private final Map<String, Animation> anims = new HashMap<>();

    private final List<CardLayout> cards = new ArrayList<>();

    private NumberSetting draggedSlider;
    /** The colour setting whose hue bar is being dragged. */
    private ColorSetting draggedHue;
    /** The colour whose hex code is being typed; the first key replaces the old code. */
    private ColorSetting hexTarget;
    private String hexInput = "";
    private boolean hexFresh;
    private float clickY;
    private float sliderX;
    private float sliderW;

    private boolean draggingWindow;
    private double grabX, grabY;
    private float dragX, dragY;

    private boolean ctxOpen;

    // Module filters
    private int filter;
    private final Animation filterAnim = new Animation(0f);

    // command palette (Ctrl+K)
    private record PaletteItem(String label, String hint, int glyph, Runnable action, Module module, int[] match, float score) {}
    private boolean paletteOpen;
    private String paletteQuery = "";
    private int paletteSel;
    private final Animation paletteA = new Animation(0f);
    private final Spring paletteSelY = new Spring(0f, 380f, 28f);
    private List<PaletteItem> paletteItems = new ArrayList<>();

    // dropdown for choice settings
    private ModeSetting dropdown;
    private ModeSetting lastDropdown;
    private float ddX;
    private float ddY;
    private float ddW;
    private float ddH;
    private final Animation ddA = new Animation(0f);

    private long lastFrameNanos;
    private float frameDt = 1f / 60f;
    long contentNanos;

    // open (shards gather) / close (shards scatter): the real menu, textured from a frame snapshot
    private static final int P_LIVE = 0, P_CAP_OPEN = 1, P_GATHER = 2, P_CAP_CLOSE = 3, P_SHATTER = 4;
    private static final float GATHER_MS = 640f;
    private static final float SHATTER_MS = 820f;
    private int phase = P_LIVE;
    // open: the window springs up out of a soft glass condensation; close: it sinks back and dissolves
    private static final float CLOSE_MS = 300f;
    private static final float DROP = 150f;          // droplet diameter the window grows out of / collapses into
    // current window shape (design units, centred in the window frame) and glass optics
    private float shapeW = WIN_W, shapeH = WIN_H, shapeR = Theme.round(32f);
    private float glassBlur = Glass.BLUR, glassThick = 18f, glassTint = Glass.TINT;
    private long openStart;
    private long closeStart;
    /** Seconds since the menu started opening (large when animations are off). */
    private float openSec = 10f;
    private long phaseNanos;
    private boolean closing;
    private int shardN;
    private float[][] shPoly = new float[0][];
    private float[] shCx = new float[0];
    private float[] shCy = new float[0];
    private float[] shDirX = new float[0];
    private float[] shDirY = new float[0];
    private float[] shFade = new float[0];
    private float[] shRadial = new float[0];
    private float[] shSpin = new float[0];
    private float[] shDrop = new float[0];

    /** Opacity multiplier applied by {@link #m(int)}. */
    float al = 1f;

    // configs view
    private record ConfigInfo(String name, long modified) {}

    private List<ConfigInfo> configInfos = new ArrayList<>();
    private long configsRefreshed;
    private long dirtyChecked;
    private boolean configDirty;
    static final int F_NAME = 0, F_CODE = 1, F_RENAME = 2, F_SKIN = 3, F_CAPE = 4;
    /** Text of the new-name, share-code and rename fields and of the two player names in Cosmetics; {@link #cfgField} is the one being typed in. */
    final String[] cfgText = {"", "", "", "", ""};
    private int cfgField;
    private static final int ASK_NONE = 0, ASK_DELETE = 1, ASK_SWITCH = 2, ASK_RENAME = 3;
    /** The row that waits for an answer, and what it asks. */
    private String cfgAskName = "";
    private int cfgAsk;
    /** The config shared last and its code, shown in its row. */
    private String cfgSharedName = "";
    private String cfgSharedCode = "";
    private String cfgHint = "";
    private long cfgDrawnNanos;
    /** What can be clicked in the last drawn frame. */
    record CfgHit(float[] r, Runnable action) {}
    final List<CfgHit> cfgHits = new ArrayList<>();
    boolean configInputFocused;
    private String configMsg = "";
    private boolean configMsgError;
    private long configMsgNanos;

    private final CosmeticsPage cosmetics = new CosmeticsPage(this);

    net.minecraft.client.gui.Font textFont() {
        return font;
    }

    public ClickGuiScreen() {
        super(Component.literal(Lang.t("Ghost")));
        nav = Theme.startPage() == 2 ? lastNav : Theme.startPage();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        if (Theme.isBlur()) extractBlurredBackground(ctx);
        if (Theme.isGlass() || Theme.isBlur()) GlassBackdrop.request();
    }

    @Override
    protected void init() {
        bindingGui = false;
        bindingEmote = bindingHud = false;
        accountOpen = false;
        refreshConfigs();
        openA.set(0f);
        scrollTarget = 0f;
        scrollAnim.set(0f);
        lastFrameNanos = 0L;
        bindingModule = null;
        bindingKey = null;
        searchFocused = false;
        ctxOpen = false;
        closing = false;
        phase = P_LIVE;
        openStart = System.nanoTime();
        // the module list starts cascading in once the window has mostly arrived
        contentNanos = System.nanoTime() + (Theme.guiAnimations() ? 180_000_000L : 0L);
    }

    /** Splits the window rectangle into relaxed Voronoi cells; every cell becomes one shard. */
    private void buildShards(float rx, float ry, float rw, float rh) {
        java.util.Random rnd = new java.util.Random(System.nanoTime());
        int cols = 6 + rnd.nextInt(2);
        int rows = 4 + rnd.nextInt(2);
        int n = cols * rows;
        float cw = rw / cols, ch = rh / rows;
        float[] px = new float[n], py = new float[n];
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                int i = r * cols + c;
                px[i] = rx + (c + 0.5f + (rnd.nextFloat() - 0.5f) * 0.8f) * cw;
                py[i] = ry + (r + 0.5f + (rnd.nextFloat() - 0.5f) * 0.8f) * ch;
            }
        }
        float[][] cells = new float[n][];
        for (int pass = 0; pass < 3; pass++) {
            for (int i = 0; i < n; i++) cells[i] = voronoiCell(i, px, py, n, rx, ry, rw, rh);
            if (pass == 2) break;
            for (int i = 0; i < n; i++) {
                float[] c = polyCentroid(cells[i]);
                px[i] += (c[0] - px[i]) * 0.45f;
                py[i] += (c[1] - py[i]) * 0.45f;
            }
        }

        shardN = n;
        shPoly = cells;
        shCx = new float[n];
        shCy = new float[n];
        shDirX = new float[n];
        shDirY = new float[n];
        shFade = new float[n];
        shRadial = new float[n];
        shSpin = new float[n];
        shDrop = new float[n];
        float wx = rx + rw / 2f, wy = ry + rh / 2f;
        for (int i = 0; i < n; i++) {
            float[] c = polyCentroid(cells[i]);
            shCx[i] = c[0];
            shCy[i] = c[1];
            float ang = (float) Math.atan2(c[1] - wy, c[0] - wx) + (rnd.nextFloat() - 0.5f) * 0.35f;
            shDirX[i] = (float) Math.cos(ang);
            shDirY[i] = (float) Math.sin(ang);
            shFade[i] = 0.55f + 0.45f * rnd.nextFloat();
            shRadial[i] = 0.65f + 0.7f * rnd.nextFloat();
            shSpin[i] = (rnd.nextFloat() - 0.5f) * 0.9f;
            shDrop[i] = 10f + rnd.nextFloat() * 50f;
        }
    }

    private static float[] voronoiCell(int i, float[] px, float[] py, int n, float rx, float ry, float rw, float rh) {
        float[] poly = {rx, ry, rx + rw, ry, rx + rw, ry + rh, rx, ry + rh};
        for (int j = 0; j < n && poly.length >= 6; j++) {
            if (j == i) continue;
            float nx = px[j] - px[i], ny = py[j] - py[i];
            float mx = (px[i] + px[j]) / 2f, my = (py[i] + py[j]) / 2f;
            poly = clipHalfPlane(poly, nx, ny, mx, my);
        }
        return poly;
    }

    /** Keeps the part of the polygon where (p - m) . n <= 0. */
    private static float[] clipHalfPlane(float[] poly, float nx, float ny, float mx, float my) {
        int cnt = poly.length / 2;
        float[] out = new float[poly.length + 4];
        int k = 0;
        for (int a = 0; a < cnt; a++) {
            int b = (a + 1) % cnt;
            float ax = poly[a * 2], ay = poly[a * 2 + 1], bx = poly[b * 2], by = poly[b * 2 + 1];
            float da = (ax - mx) * nx + (ay - my) * ny;
            float db = (bx - mx) * nx + (by - my) * ny;
            if (da <= 0f) {
                out[k++] = ax;
                out[k++] = ay;
            }
            if ((da < 0f && db > 0f) || (da > 0f && db < 0f)) {
                float t = da / (da - db);
                out[k++] = ax + (bx - ax) * t;
                out[k++] = ay + (by - ay) * t;
            }
        }
        return java.util.Arrays.copyOf(out, k);
    }

    private static float[] polyCentroid(float[] poly) {
        int cnt = poly.length / 2;
        if (cnt == 0) return new float[]{0f, 0f};
        float a = 0f, cx = 0f, cy = 0f;
        for (int i = 0; i < cnt; i++) {
            int j = (i + 1) % cnt;
            float cross = poly[i * 2] * poly[j * 2 + 1] - poly[j * 2] * poly[i * 2 + 1];
            a += cross;
            cx += (poly[i * 2] + poly[j * 2]) * cross;
            cy += (poly[i * 2 + 1] + poly[j * 2 + 1]) * cross;
        }
        if (Math.abs(a) < 1e-4f) return new float[]{poly[0], poly[1]};
        return new float[]{cx / (3f * a), cy / (3f * a)};
    }

    private boolean busy() {
        return closing;
    }

    /**
     * Damped spring from 0 to 1 (slightly under-damped: a few percent of overshoot, then it settles).
     * @param t seconds
     */
    private static float spring(float t) {
        if (t <= 0f) return 0f;
        double w = 2.0 * Math.PI * 2.1;     // natural frequency
        double z = 0.68;                     // damping ratio
        double wd = w * Math.sqrt(1.0 - z * z);
        double v = 1.0 - Math.exp(-z * w * t) * (Math.cos(wd * t) + (z * w / wd) * Math.sin(wd * t));
        return (float) v;
    }

    /** 0..1 entrance of an element that starts {@code delay} seconds into the opening. */
    private float enter(float delay, float dur) {
        return easeOutN(clamp01((openSec - delay) / dur), 3f);
    }

    @Override
    public void onClose() {
        if (closing) return;
        if (ConfigManager.isAutoSave() && ConfigManager.isDirty()) ConfigManager.save();
        if (Theme.guiAnimations()) {
            closing = true;
            closeStart = System.nanoTime();
            popup.close();
            ctxOpen = accountOpen = false;
            dropdown = null;
            paletteOpen = false;
            return;
        }
        super.onClose();
    }

    // ═════════════════════════════════════════════════════════════════
    // Helpers
    // ═════════════════════════════════════════════════════════════════

    static float s(float em) {
        return em / 11f;
    }

    private static boolean glassOn() {
        return Theme.isGlass() && Glass.available();
    }

    int m(int color) {
        return Theme.mulAlpha(color, al);
    }

    static float since(long start) {
        return (System.nanoTime() - start) / 1_000_000f;
    }

    void resetContent() {
        inspect(null);
        scrollAnim.set(0f);
        contentNanos = System.nanoTime();
    }

    float anim(String id, boolean on, float dt) {
        return anims.computeIfAbsent(id, k -> new Animation(0f)).update(on ? 1f : 0f, dt, 22f);
    }

    static boolean hit(float mx, float my, float x, float y, float w, float h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }

    private static boolean in(float mx, float my, float[] r) {
        return hit(mx, my, r[0], r[1], r[2], r[3]);
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    static float clamp01(float v) {
        return clamp(v, 0f, 1f);
    }

    /** Room for the category bar next to the window, in the order bottom, top, left, right. */
    private final Animation[] room = new Animation[4];

    private float room(int side) {
        if (room[side] == null) room[side] = new Animation(Theme.bar() == side ? DOCK_ROOM : 0f);
        return room[side].get();
    }

    private void updateRoom(float dt) {
        for (int side = 0; side < 4; side++) {
            float want = Theme.bar() == side ? DOCK_ROOM : 0f;
            room(side);
            if (Theme.guiAnimations()) room[side].update(want, dt, 14f);
            else room[side].set(want);
        }
    }

    private float totalW() { return WIN_W + room(Theme.BAR_LEFT) + room(Theme.BAR_RIGHT); }
    private float totalH() { return WIN_H + room(Theme.BAR_TOP) + room(Theme.BAR_BOTTOM); }

    private float originX(float scale) {
        return (width - totalW() * scale) / 2f + room(Theme.BAR_LEFT) * scale + dragX;
    }

    private float originY(float scale) {
        return (height - totalH() * scale) / 2f + room(Theme.BAR_TOP) * scale + dragY;
    }

    private float uiScale() {
        float fit = Math.min(width / totalW(), height / totalH());
        return Math.max(0.01f, Math.min(2.5f, fit * Math.min(0.97f, 0.86f * Theme.guiScale())));
    }

    private float deltaSeconds() {
        long now = System.nanoTime();
        float dt = lastFrameNanos == 0L ? 1f / 60f : (now - lastFrameNanos) / 1_000_000_000f;
        lastFrameNanos = now;
        return clamp(dt, 0f, 0.1f);
    }

    private float searchX() { return WIN_W - PAD - SEARCH_W - 84f; }
    private float searchY() { return 22f; }

    // ═════════════════════════════════════════════════════════════════
    // Render
    // ═════════════════════════════════════════════════════════════════

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        if (width <= 0 || height <= 0) return;

        float dt = deltaSeconds();
        frameDt = dt;
        cursorBlink = (cursorBlink + dt * 1.6f) % 1f;
        float open = openA.update(1f, dt, 20f);
        updateRoom(dt);

        float scale = uiScale();
        float px = originX(scale);
        float py = originY(scale);

        // snapshot hand-over
        if (phase == P_CAP_OPEN) {
            if (ShardSnapshot.ready()) {
                buildShards(px, py, WIN_W * scale, WIN_H * scale);
                phase = P_GATHER;
                phaseNanos = System.nanoTime();
            } else if (ShardSnapshot.failed() || since(phaseNanos) > 400f) {
                phase = P_LIVE;
            }
        } else if (phase == P_CAP_CLOSE) {
            if (ShardSnapshot.ready()) {
                buildShards(px, py, WIN_W * scale, WIN_H * scale);
                phase = P_SHATTER;
                phaseNanos = System.nanoTime();
            } else if (ShardSnapshot.failed() || since(phaseNanos) > 400f) {
                phase = P_LIVE;
                closing = false;
                super.onClose();
                return;
            }
        }

        if (phase == P_GATHER) {
            float t = clamp01(since(phaseNanos) / GATHER_MS);
            float e = 0.8f * (1f - easeOutN(t, 3f));
            if (t >= 1f || e < 0.004f) {
                phase = P_LIVE;
            } else {
                ctx.fill(0, 0, width, height, Theme.mulAlpha(Theme.dimColor(), easeOut(t)));
                drawShards(ctx, e, true);
                return;
            }
        } else if (phase == P_SHATTER) {
            float t = clamp01(since(phaseNanos) / SHATTER_MS);
            if (t >= 1f) {
                closing = false;
                phase = P_LIVE;
                super.onClose();
                return;
            }
            ctx.fill(0, 0, width, height, Theme.mulAlpha(Theme.dimColor(), 1f - easeOut(t)));
            drawShards(ctx, t, false);
            return;
        }

        boolean anim = Theme.guiAnimations();
        float lx = (mouseX - px) / scale;
        float ly = (mouseY - py) / scale;

        openSec = anim ? since(openStart) / 1000f : 10f;
        float winA, dim, contentFade = 1f;
        if (closing) {
            float t = clamp01(since(closeStart) / CLOSE_MS);
            if (t >= 1f) {
                closing = false;
                super.onClose();
                return;
            }
            // the window draws itself back into a capsule (height first), then a droplet, and pops
            float ty = clamp01(t / 0.72f), tx = clamp01((t - 0.14f) / 0.86f);
            shapeH = WIN_H - (WIN_H - DROP) * ty * ty * ty;
            shapeW = WIN_W - (WIN_W - DROP) * tx * tx * tx;
            shapeR = shapeRadius(shapeW, shapeH);
            winA = 1f - smooth(0.72f, 1f, t);
            glassBlur = 2f + (Glass.BLUR - 2f) * (1f - smooth(0.55f, 1f, t));
            glassThick = Math.min(18f, Math.min(shapeW, shapeH) * 0.3f);
            glassTint = Glass.TINT * (1f - smooth(0.4f, 0.95f, t));
            dim = 1f - easeOutN(t, 2f);
            contentFade = 1f - smooth(0f, 0.32f, t);
        } else if (anim) {
            // a liquid droplet of glass swells into the window: width and height spring at different rates
            // (squash and stretch), the corners relax from fully round, and a lens magnifies the world
            // while the droplet is small
            float sx = springF(openSec, 2.4f, 0.70f);
            float sy = springF(openSec - 0.04f, 2.15f, 0.66f);
            shapeW = DROP + (WIN_W - DROP) * sx;
            shapeH = DROP + (WIN_H - DROP) * sy;
            shapeR = shapeRadius(shapeW, shapeH);
            winA = smooth(0f, 0.08f, openSec);
            glassBlur = 2f + (Glass.BLUR - 2f) * easeOutN(openSec / 0.5f, 4f);
            glassThick = Math.min(10f + 8f * easeOutN(openSec / 0.45f, 3f), Math.min(shapeW, shapeH) * 0.45f);
            glassTint = Glass.TINT * smooth(0.05f, 0.45f, openSec);
            dim = easeOut(clamp01(openSec / 0.3f));
        } else {
            shapeW = WIN_W;
            shapeH = WIN_H;
            shapeR = Theme.round(32f);
            winA = open;
            glassBlur = Glass.BLUR;
            glassThick = 18f;
            glassTint = Glass.TINT;
            dim = open;
        }

        ctx.fill(0, 0, width, height, Theme.mulAlpha(Theme.dimColor(), dim));

        Matrix3x2fStack pose = ctx.pose();
        pose.pushMatrix();
        pose.translate(px, py);
        pose.scale(scale, scale);

        scrollAnim.update(scrollTarget, dt, 22f);
        layout(scrollAnim.get(), dt);
        scrollTarget = clamp(scrollTarget, 0f, maxScroll);

        float contentA = winA * contentFade;

        al = winA;
        drawWindow(ctx);

        // the content sits at its final place and is revealed by the growing shape
        boolean morphing = shapeW < WIN_W - 0.5f || shapeH < WIN_H - 0.5f;
        float sx0 = (WIN_W - shapeW) / 2f, sy0 = (WIN_H - shapeH) / 2f;
        if (morphing) {
            ctx.enableScissor(Math.round(sx0), Math.round(sy0), Math.round(sx0 + shapeW), Math.round(sy0 + shapeH));
        }

        al = contentA;
        {
            pose.pushMatrix();
            float hoverX = paletteOpen || popup.isOpen() || ctxOpen || accountOpen || expandedModule != null ? -1000f : lx;
            float te = anim ? enter(0.15f, 0.30f) : 1f;
            pose.pushMatrix();
            pose.translate(0f, -6f * (1f - te));
            al = contentA * te;
            drawTopBar(ctx, hoverX, ly, dt);
            pose.popMatrix();
            al = contentA;
            ctx.enableScissor(0, 0, (int) WIN_W, Math.round(WIN_H - 12f));
            drawContent(ctx, hoverX, ly, dt);
            ctx.disableScissor();
            pose.popMatrix();
        }

        if (morphing) ctx.disableScissor();

        al = contentA;
        drawDock(ctx, lx, ly, dt);
        drawAccount(ctx, lx, ly, dt);
        drawSheet(ctx, lx, ly, contentA, dt);
        al = contentA;
        drawToast(ctx);
        drawDropdown(ctx, lx, ly, dt);

        al = 1f;
        if (!closing) {
            drawPalette(ctx, lx, ly, dt);
            popup.render(ctx, WIN_W, WIN_H, glassOn() ? Theme.round(32f) : Theme.round(24f), dt, lx, ly);
            drawContextMenu(ctx, lx, ly, dt);
            drawAccountPanel(ctx, lx, ly, dt);
        }

        pose.popMatrix();
    }

    /** Corners go from fully round (a droplet / capsule) to the window radius as the shape grows. */
    private static float shapeRadius(float w, float h) {
        float grow = clamp01(Math.min((w - DROP) / (WIN_W - DROP), (h - DROP) / (WIN_H - DROP)));
        float k = smooth(0.05f, 0.9f, grow);
        return Math.min(w, h) / 2f * (1f - k) + (Theme.round(32f)) * k;
    }

    /** Damped spring 0 -> 1. @param hz natural frequency, @param zeta damping ratio (< 1 overshoots) */
    private static float springF(float t, float hz, float zeta) {
        if (t <= 0f) return 0f;
        double w = 2.0 * Math.PI * hz;
        double wd = w * Math.sqrt(1.0 - zeta * zeta);
        return (float) (1.0 - Math.exp(-zeta * w * t) * (Math.cos(wd * t) + (zeta * w / wd) * Math.sin(wd * t)));
    }

    private float[] dropdownRect() {
        ModeSetting m = dropdown != null ? dropdown : lastDropdown;
        if (m == null) return new float[]{0f, 0f, 0f, 0f};
        float itemH = 24f;
        float h = m.count() * itemH + 8f;
        // wide enough for the longest option plus the tick (and the sky preview dot)
        float text = 0f;
        for (int i = 0; i < m.count(); i++) text = Math.max(text, RenderUtils.stringWidth(Msdf.Face.MEDIUM, Lang.t(m.optionAt(i))));
        float w = Math.max(Math.max(ddW, 120f), text * s(12f) + (Sky.isStyle(m) ? 31f : 14f) + 30f);
        float x = ddX + ddW - w;
        float y = ddY + ddH + 4f;
        if (y + h > WIN_H - 8f) y = Math.max(8f, ddY - h - 4f);
        return new float[]{x, y, w, h};
    }

    private void drawDropdown(GuiGraphicsExtractor ctx, float mx, float my, float dt) {
        float p = ddA.update(dropdown != null ? 1f : 0f, dt, 26f);
        ModeSetting m = dropdown != null ? dropdown : lastDropdown;
        if (p < 0.03f || m == null) return;

        float[] r = dropdownRect();
        float itemH = 24f;
        float slide = (1f - p) * 4f;
        float x = r[0], y = r[1] + slide, w = r[2], h = r[3];
        float saved = al;
        al = p;
        com.ghostvisuals.client.hud.HudStyle.surface(ctx, x, y, w, h, 8f, 0xFF151517, al);
        for (int row = 0; row < m.count(); row++) {
            int i = m.inRow(row);
            float iy = y + 4f + row * itemH;
            if (m.hasLineAbove(row)) RenderUtils.hLine(ctx, x + 14f, iy, w - 28f, m(0x24FFFFFF));
            boolean selected = i == m.getIndex();
            boolean hv = hit(mx, my, x + 4f, iy, w - 8f, itemH);
            float v = anim("dd" + System.identityHashCode(m) + i, hv, dt);
            int ink = Theme.mix(TEXT_2, INK, selected ? 1f : v);
            boolean sky = Sky.isStyle(m);
            if (sky) RenderUtils.roundedGradient(ctx, x + 11f, iy + 6f, 12f, 12f, 6f,
                    m(Sky.previewColor(i, false)), m(Sky.previewColor(i, true)));
            Identifier dot = sky ? Photos.get("dot/" + Sky.photoName(i)) : null;
            if (dot != null) ImgSdf.draw(ctx, dot, x + 10f, iy + 5f, 14f, 14f, 7f, m(0xFFFFFFFF));
            RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, Lang.t(m.optionAt(i)), x + (sky ? 31f : 14f),
                    iy + itemH / 2f, m(ink), s(12f));
            if (selected) {
                RenderUtils.lucide(ctx, Msdf.CHECK, x + w - 16f, iy + itemH / 2f, 11f, m(INK));
            }
        }
        al = saved;
    }

    // ═════════════════════════════════════════════════════════════════
    // Home page: what is playing (with lyrics) and live stats
    // ═════════════════════════════════════════════════════════════════

    private static final java.time.format.DateTimeFormatter CLOCK_FORMAT =
            java.time.format.DateTimeFormatter.ofPattern("HH:mm");
    private static final java.time.format.DateTimeFormatter DATE_FORMAT =
            java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH);
    private static final float MUSIC_H = 216f;
    private static final float STATS_Y = LIST_TOP + MUSIC_H + 12f;
    private static final float STATS_H = 82f;
    private static final float COVER = 168f;
    private static final float MEDIA_X = gridX + 24f + COVER + 28f;
    private static final float CONTROLS_Y = LIST_TOP + 189f;

    private final Animation playPulse = new Animation(1f);
    private int ghostWord = -1;
    private long ghostBeat;
    private String lyricSong = "";
    private String lyricNow = "";
    private String lyricPrev = "";
    private long lyricNanos;

    private boolean isHomeView() {
        return nav == 0 && searchQuery.isEmpty();
    }

    /** 0..1 eased entrance of the n-th block of the page (staggered). */
    private float homeIn(int n) {
        if (!Theme.guiAnimations()) return 1f;
        return easeOutN(clamp01((since(contentNanos) - n * 55f) / 340f), 3f);
    }

    private static float controlX(int i) {
        return MEDIA_X + 16f + i * 46f;
    }

    private boolean homeClick(float mx, float my, int button) {
        if (button != 0) return true;
        MediaBridge media = MediaBridge.get();
        if (media.hasSession()) {
            for (int i = 0; i < 3; i++) {
                if (hit(mx, my, controlX(i) - 18f, CONTROLS_Y - 17f, 36f, 34f)) {
                    if (i == 0) media.previous();
                    else if (i == 1) media.toggle();
                    else media.next();
                    playPulse.set(i == 1 ? 0f : playPulse.get());
                    return true;
                }
            }
        }

        return true;
    }

    private final Map<String, Animation> counters = new HashMap<>();

    private float counter(String id, float target, float dt) {
        return counters.computeIfAbsent(id, k -> new Animation(target)).update(target, dt, 9f);
    }

    /** One thin line with a dot on the newest value; it scrolls smoothly between samples. */
    private void spark(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float[] data, int n, float max, int color) {
        if (n < 3) return;
        int from = data.length - n;
        float step = w / (n - 2);
        float phase = com.ghostvisuals.client.hud.StatsSampler.phase();
        float prevX = x;
        float prevY = sparkY(y, h, data[from] + (data[from + 1] - data[from]) * phase, max);
        for (int i = 1; i < n; i++) {
            float px = x + (i - phase) * step;
            float value = data[from + i];
            // the newest sample slides in from the right edge
            if (i == n - 1) {
                px = x + w;
                value = data[from + i - 1] + (value - data[from + i - 1]) * phase;
            }
            float py = sparkY(y, h, value, max);
            Sdf.line(ctx, prevX, prevY, px, py, 1.1f, m(color));
            prevX = px;
            prevY = py;
        }
        RenderUtils.dot(ctx, prevX, prevY, 3f, m(color));
    }

    private static float sparkY(float y, float h, float value, float max) {
        return y + h - Math.min(1f, value / max) * h;
    }

    private void stat(GuiGraphicsExtractor ctx, float x, String label, String value, String unit, float[] data, int n, float dt) {
        float y = STATS_Y - scrollAnim.get();
        RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, label, x + 18f, y + 24f, m(MUTED), s(11f));
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, value, x + 18f, y + 52f, m(INK), s(21f));
        float vw = RenderUtils.stringWidth(Msdf.Face.MEDIUM, value) * s(21f);
        RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, unit, x + 23f + vw, y + 56f, m(MUTED), s(10.5f));
        float colW = gridW / 3f;
        float max = 1f;
        for (int i = data.length - n; i < data.length; i++) max = Math.max(max, data[i]);
        // the scale eases too, so the whole line does not jump when a new peak arrives
        spark(ctx, x + colW * 0.46f, y + 22f, colW * 0.46f, STATS_H - 42f, data, n, counter(label + " max", max * 1.12f, dt),
                Theme.isMono() ? TEXT_2 : Theme.accent());
    }

    private void drawHome(GuiGraphicsExtractor ctx, float mx, float my, float dt) {
        float base = al;
        al = base * homeIn(1);
        ctx.pose().pushMatrix();
        ctx.pose().translate(0f, 16f * (1f - homeIn(1)));
        drawNowPlaying(ctx, mx, my, dt);
        ctx.pose().popMatrix();

        // live stats
        Minecraft mc = Minecraft.getInstance();
        al = base * homeIn(2);
        ctx.pose().pushMatrix();
        ctx.pose().translate(0f, 16f * (1f - homeIn(2)));
        moduleShadow(ctx, gridX, STATS_Y - scrollAnim.get(), gridW, STATS_H);
        float colW = gridW / 3f;
        int n = com.ghostvisuals.client.hud.StatsSampler.size();
        float[] fps = com.ghostvisuals.client.hud.StatsSampler.fps();
        float fpsNow = counter("fps", n > 0 ? fps[fps.length - 1] : mc.getFps(), dt);
        stat(ctx, gridX, Lang.t("Frames per second"), String.valueOf(Math.round(fpsNow)), "fps",
                fps, n, dt);
        float[] ping = com.ghostvisuals.client.hud.StatsSampler.ping();
        float pingNow = counter("ping", ping[ping.length - 1], dt);
        boolean hasPing = mc.getConnection() != null && !mc.isLocalServer() && ping[ping.length - 1] > 0f;
        stat(ctx, gridX + colW, "Ping", hasPing ? String.valueOf(Math.round(pingNow)) : "-", "ms", ping, n, dt);
        float[] mem = com.ghostvisuals.client.hud.StatsSampler.speed();
        float memNow = counter("mem", mem[mem.length - 1], dt);
        stat(ctx, gridX + colW * 2f, Lang.t("Memory"), String.valueOf(Math.round(memNow)), "MB", mem, n, dt);
        ctx.pose().popMatrix();

        al = base;
    }

    private void drawNowPlaying(GuiGraphicsExtractor ctx, float mx, float my, float dt) {
        MediaBridge media = MediaBridge.get();
        media.start();
        float y = LIST_TOP;
        moduleShadow(ctx, gridX, y, gridW, MUSIC_H);
        boolean session = media.hasSession();
        float coverX = gridX + 24f, coverY = y + 24f;
        Identifier art = session ? media.thumbnail() : null;
        int accent = Theme.isMono() ? (session ? media.tint() : INK) : Theme.accent();

        // the cover breathes with the music and sinks a little while paused
        float playing = anim("playing", session && media.isPlaying(), dt);
        float beat = Theme.guiAnimations() && session ? clamp01(media.level()) : 0f;
        float grow = -5f * (1f - playing) + 2.5f * anim("beat", beat > 0.35f, dt);
        float cx = coverX - grow, cy = coverY - grow, size = COVER + grow * 2f;
        if (!solidMode()) {
            RenderUtils.shadow(ctx, cx, cy, size, size, 22f, 26, session ? accent & 0xFFFFFF : 0, al * (session ? 0.22f : 0.3f));
        }
        if (art != null) {
            ImgSdf.draw(ctx, art, cx, cy, size, size, 22f, m(0xFFFFFFFF));
        } else {
            RenderUtils.rounded(ctx, cx, cy, size, size, 22f, m(0x1CFFFFFF));
            float bob = Theme.guiAnimations() ? (float) Math.sin(System.nanoTime() / 4.5e8) * 3f : 0f;
            RenderUtils.lucide(ctx, Msdf.MUSIC, cx + size / 2f, cy + size / 2f + bob, 52f, m(MUTED));
        }

        float textW = gridX + gridW - 28f - MEDIA_X;
        if (!session) {
            RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, Lang.t("Nothing playing"), MEDIA_X, y + 92f, m(INK), s(24f));
            RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, Lang.t("Start a song in Spotify or any player and it shows up here."),
                    MEDIA_X, y + 122f, m(MUTED), s(13f));
            return;
        }

        // equalizer and title
        for (int i = 0; i < 4; i++) {
            float wave = 0.5f + 0.5f * (float) Math.sin(System.nanoTime() / (1.1e8 + i * 2.3e7) + i * 1.7);
            float h = 3f + (media.isPlaying() && Theme.guiAnimations() ? 10f * wave * (0.35f + 0.65f * beat) : 0f);
            RenderUtils.rounded(ctx, MEDIA_X + i * 5f, y + 36f - h, 3f, h, 1.5f, m(accent));
        }
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, media.isPlaying() ? Lang.t("NOW PLAYING") : Lang.t("PAUSED"), MEDIA_X + 27f,
                y + 30f, m(MUTED), s(10.5f));
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, RenderUtils.clip(font, media.title(), textW, s(26f)), MEDIA_X,
                y + 57f, m(INK), s(26f));
        RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, RenderUtils.clip(font, media.artist(), textW, s(14f)), MEDIA_X,
                y + 83f, m(MUTED), s(14f));

        drawLyrics(ctx, media, y, textW, dt);

        // progress
        float duration = media.duration();
        float position = media.position();
        float barY = y + 162f;
        RenderUtils.rounded(ctx, MEDIA_X, barY - 2.5f, textW, 5f, 2.5f, m(0x26FFFFFF));
        if (duration > 0f) {
            float p = clamp01(position / duration);
            RenderUtils.rounded(ctx, MEDIA_X, barY - 2.5f, Math.max(5f, textW * p), 5f, 2.5f, m(accent));
            RenderUtils.dot(ctx, MEDIA_X + textW * p, barY, 5f, m(INK));
            RenderUtils.textRight(ctx, Msdf.Face.REGULAR, time(position) + " / " + time(duration), MEDIA_X + textW,
                    CONTROLS_Y, m(MUTED), s(11.5f));
        }

        float pulse = playPulse.update(1f, dt, 10f);
        for (int i = 0; i < 3; i++) {
            float bx = controlX(i);
            float hv = anim("media" + i, hit(mx, my, bx - 18f, CONTROLS_Y - 17f, 36f, 34f), dt);
            if (i != 1) {
                // skip buttons are bare icons, a soft disc only shows under the mouse
                RenderUtils.dot(ctx, bx, CONTROLS_Y, 13f + 2f * hv, m(Theme.mulAlpha(0x1CFFFFFF, hv)));
                MenuDraw.skipIcon(ctx, bx, CONTROLS_Y, 1f + 0.08f * hv, i == 0 ? -1f : 1f, m(Theme.mix(TEXT_2, INK, hv)));
                continue;
            }
            // the main one is made of the same material as the panel: a tinted disc with a lit rim
            float r = 17f * (0.86f + 0.14f * pulse) + 1f * hv, d = r * 2f;
            int tint = Theme.isMono() ? 0xFFFFFFFF : Theme.accent();
            int rim = Theme.mix(tint, 0xFFFFFFFF, 0.45f);
            if (solidMode()) {
                Glass.solidCard(ctx, bx - r, CONTROLS_Y - r, d, d, r, hv, 1f, al);
            } else {
                RenderUtils.rounded(ctx, bx - r, CONTROLS_Y - r, d, d, r, m(Theme.withAlpha(tint, (Theme.isMono() ? 0.13f : 0.26f) + 0.10f * hv)));
                Sdf.draw(ctx, bx - r, CONTROLS_Y - r, d, d, r, 0.8f, 0f, m(Theme.withAlpha(rim, 0.55f + 0.2f * hv)), m(Theme.withAlpha(rim, 0.12f)));
            }
            if (media.isPlaying()) {
                RenderUtils.rounded(ctx, bx - 5.5f, CONTROLS_Y - 6.5f, 4f, 13f, 1.4f, m(INK));
                RenderUtils.rounded(ctx, bx + 1.5f, CONTROLS_Y - 6.5f, 4f, 13f, 1.4f, m(INK));
            } else {
                MenuDraw.softTriangle(ctx, bx - 4.2f, bx + 7f, CONTROLS_Y, 6.8f, m(INK));
            }
        }
    }

    /** The sung line, with the one before it sliding up and fading above. */
    private void drawLyrics(GuiGraphicsExtractor ctx, MediaBridge media, float y, float textW, float dt) {
        Lyrics lyrics = Lyrics.get();
        lyrics.enabled = Theme.lyrics();
        if (!Theme.lyrics()) return;

        String song = media.title() + '\n' + media.artist();
        Lyrics.Highlight word = lyrics.highlight(media.title(), media.artist(), media.position(), media.duration());
        String line = word.text();
        if (!song.equals(lyricSong)) {
            lyricSong = song;
            lyricNow = "";
            lyricPrev = "";
        }
        if (!line.equals(lyricNow)) {
            lyricPrev = lyricNow;
            lyricNow = line;
            lyricNanos = System.nanoTime();
        }
        float t = Theme.guiAnimations() ? easeOutN(clamp01(since(lyricNanos) / 380f), 3f) : 1f;
        if (lyricNow.isEmpty()) {
            RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, Lang.t("No synced lyrics at this moment"), MEDIA_X, y + 128f,
                    m(Theme.mulAlpha(MUTED, 0.7f)), s(12.5f));
            return;
        }
        if (!lyricPrev.isEmpty()) {
            RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, RenderUtils.clip(font, lyricPrev, textW, s(12f)), MEDIA_X,
                    y + 108f + 14f * (1f - t), m(Theme.mulAlpha(MUTED, 0.75f)), s(12f));
        }
        float size = s(18f);
        float w = RenderUtils.stringWidth(Msdf.Face.MEDIUM, lyricNow) * size;
        if (w > textW) size *= Math.max(0.65f, textW / w);
        float baseline = y + 132f + 12f * (1f - t);
        int muted = m(Theme.mulAlpha(MUTED, t));
        int bright = m(Theme.mulAlpha(Theme.isMono() ? INK : Theme.accent(), t));
        Msdf.Face face = Msdf.Face.MEDIUM;
        String before = lyricNow.substring(0,word.start());
        String focus = lyricNow.substring(word.start(),word.end());
        String after = lyricNow.substring(word.end());
        float prefix = RenderUtils.stringWidth(face,before)*size;
        float active = RenderUtils.stringWidth(face,focus)*size;
        float overflow = Math.max(0f,w*size/s(18f)-textW);
        if (overflow > 0) {
            while (prefix+active > textW && !before.isEmpty()) {
                int space = before.indexOf(' ');
                before = space < 0 ? "" : before.substring(space+1);
                prefix = RenderUtils.stringWidth(face,before)*size;
            }
            if (active > textW) {
                size *= textW/active;
                active = textW;
            }
            after = textW-prefix-active > s(18f) ? RenderUtils.clip(font,after,textW-prefix-active,size) : "";
        }
        RenderUtils.textCentered(ctx,face,before,MEDIA_X,baseline,muted,size);
        if (ghostWord != word.start()) {
            ghostWord = word.start();
            ghostBeat = System.nanoTime();
        }
        float beat = Theme.guiAnimations() ? Math.min(1,(System.nanoTime()-ghostBeat)/220000000f) : 1;
        RenderUtils.textCentered(ctx,face,focus,MEDIA_X+prefix,baseline-2f*(float)Math.sin(Math.PI*beat),bright,size);
        RenderUtils.textCentered(ctx,face,after,MEDIA_X+prefix+active,baseline,muted,size);
    }

    private static String time(float seconds) {
        int total = (int) seconds;
        return total / 60 + ":" + (total % 60 < 10 ? "0" : "") + total % 60;
    }


    // ═════════════════════════════════════════════════════════════════
    // Command palette
    // ═════════════════════════════════════════════════════════════════

    private static final float PAL_W = 520f;
    private static final float PAL_ROW = 38f;
    private static final int PAL_MAX = 8;

    private float palX() {
        return (WIN_W - PAL_W) / 2f;
    }

    private float palY() {
        return 92f;
    }

    private float palH() {
        return 56f + Math.max(1, Math.min(PAL_MAX, paletteItems.size())) * PAL_ROW + 34f;
    }

    private void openPalette() {
        paletteOpen = true;
        paletteQuery = "";
        paletteSel = 0;
        searchFocused = false;
        configInputFocused = false;
        dropdown = null;
        rebuildPalette();
        paletteSelY.set(0f);
    }

    private void closePalette() {
        paletteOpen = false;
    }

    /** Subsequence match: returns the matched character indices or null. */
    private static int[] fuzzy(String text, String q) {
        if (q.isEmpty()) return new int[0];
        String t = text.toLowerCase(Locale.ROOT), ql = q.toLowerCase(Locale.ROOT);
        int[] idx = new int[ql.length()];
        int from = 0;
        for (int i = 0; i < ql.length(); i++) {
            int at = t.indexOf(ql.charAt(i), from);
            if (at < 0) return null;
            idx[i] = at;
            from = at + 1;
        }
        return idx;
    }

    private static float fuzzyScore(String text, int[] idx) {
        float score = 0f;
        for (int k = 0; k < idx.length; k++) {
            if (k > 0 && idx[k] == idx[k - 1] + 1) score += 3f;
            if (idx[k] == 0 || text.charAt(idx[k] - 1) == ' ') score += 2f;
        }
        if (idx.length > 0) score -= idx[0] * 0.15f;
        return score - text.length() * 0.03f;
    }

    private static boolean matchesText(String text, String query) {
        return text.toLowerCase(Locale.ROOT).contains(query)
                || PolishSearch.text(text).toLowerCase(Locale.ROOT).contains(query);
    }

    // The search index needs Polish labels even when the interface is in English.
    private static final class PolishSearch {
        private static final java.util.Map<String, String> labels = new java.util.HashMap<>();
        static {
            try (var in = Lang.class.getResourceAsStream("/assets/ghostvisuals/ui/pl.json")) {
                if (in != null) com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in,
                        java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject().entrySet()
                        .forEach(e -> labels.put(e.getKey(), e.getValue().getAsString()));
            } catch (java.io.IOException | RuntimeException error) {
                com.ghostvisuals.GhostMod.LOGGER.warn("Could not index Polish labels", error);
            }
        }
        static String text(String key) { return labels.getOrDefault(key, key); }
    }

    /** First matching option, in the current display language. */
    private static String matchingSetting(Module mod, String q) {
        for (Setting setting : mod.getSettings()) {
            if (matchesText(setting.getName(), q)) return Lang.t(setting.getName());
        }
        return null;
    }

    /** Reveal a module inline from a command result. */
    private void openModuleSettings(Module mod) {
        if (!mod.isListed()) {
            openCosmetics(CosmeticsPage.tabOf(mod));
            inspect(mod);
            return;
        }
        int page = 2;
        for (int i = 3; i < cosmeticsNav(); i++) {
            if (navCategory(i) == mod.getCategory()) {
                page = i;
                break;
            }
        }
        goTo(page);
        filter = 0;
        inspect(mod);
    }

    private void openCosmetics(int tab) {
        goTo(cosmeticsNav());
        cosmetics.open(tab);
    }

    private void rebuildPalette() {
        List<PaletteItem> all = new ArrayList<>();
        String q = paletteQuery.trim();

        // pages
        for (int i = 0; i <= configsNav(); i++) {
            final int page = i;
            all.add(new PaletteItem(navLabel(i), Lang.t("Page"), navGlyph(i), () -> goTo(page), null, new int[0], 0f));
        }
        // actions
        all.add(new PaletteItem(Lang.t("Appearance"), Lang.t("Action"), Msdf.PALETTE, () -> popup.toggle(), null, new int[0], 0f));
        all.add(new PaletteItem(Lang.t("HUD layout"), Lang.t("Action"), Msdf.PANEL, () -> {
            if (com.ghostvisuals.client.hud.HudManager.get() != null) {
                Minecraft.getInstance().gui.setScreen(new HudEditorScreen(this));
            }
        }, null, new int[0], 0f));
        all.add(new PaletteItem(Lang.t("GhostVisuals online: ") + (com.ghostvisuals.client.online.GhostOnline.isOn() ? Lang.t("ON") : Lang.t("OFF")), Lang.t("Action"), Msdf.GLOBE,
                () -> com.ghostvisuals.client.online.GhostOnline.set(!com.ghostvisuals.client.online.GhostOnline.isOn()), null, new int[0], 0f));
        // modules
        for (Module mod : ModuleManager.getInstance().getModules()) {
            if (!mod.isListed()) continue;
            String hint = Lang.t(mod.getCategory().getDisplayName())
                    + (mod.getKey() == GLFW.GLFW_KEY_UNKNOWN || mod.getKey() == 0 ? "" : "   " + Lang.t(mod.getKeyName()));
            all.add(new PaletteItem(mod.getName(), hint, glyph(mod.getCategory()), mod::toggle, mod, new int[0], 0f));
        }

        // things to wear: Enter puts them on
        if (!q.isEmpty()) {
            String[] knives = com.ghostvisuals.client.module.modules.visuals.KnifeModule.knives();
            int styles = com.ghostvisuals.client.module.modules.visuals.KnifeModule.styles().length;
            for (int i = 0; i < knives.length * styles; i++) {
                int knife = i / styles, style = i % styles;
                all.add(new PaletteItem(com.ghostvisuals.client.module.modules.visuals.KnifeModule.name(knife, style), Lang.t("Melee"), Msdf.SPARKLES, () -> {
                    openCosmetics(CosmeticsPage.MELEE);
                    CosmeticsPage.knives().equip(knife, style);
                }, null, new int[0], 0f));
            }
        }

        // the pages of Cosmetics, the skins of the game and the capes
        if (!q.isEmpty()) {
            for (int i = 0; i < CosmeticsPage.TABS.length; i++) {
                int tab = i;
                all.add(new PaletteItem(CosmeticsPage.TABS[i], Lang.t("Cosmetics"), Msdf.SPARKLES, () -> openCosmetics(tab), null, new int[0], 0f));
            }
            for (int i = 0; i < com.ghostvisuals.client.module.modules.visuals.Hats.NAMES.length; i++) {
                int item = i;
                all.add(new PaletteItem(Lang.t(com.ghostvisuals.client.module.modules.visuals.Hats.NAMES[i]), Lang.t("Hats"), Msdf.SPARKLES, () -> {
                    openCosmetics(CosmeticsPage.HATS);
                    CosmeticsPage.hats().wear(item);
                }, null, new int[0], 0f));
            }
            for (int i = 0; i < com.ghostvisuals.client.cosmetics.Back.NAMES.length; i++) {
                int item = i;
                all.add(new PaletteItem(Lang.t(com.ghostvisuals.client.cosmetics.Back.NAMES[i]), Lang.t("On your back"), Msdf.SPARKLES, () -> {
                    openCosmetics(CosmeticsPage.BACK);
                    com.ghostvisuals.client.cosmetics.Back.wear(item);
                }, null, new int[0], 0f));
            }
            for (String name : com.ghostvisuals.client.cosmetics.Cosmetics.DEFAULTS) {
                all.add(new PaletteItem(name, Lang.t("Skins"), Msdf.SPARKLES, () -> {
                    openCosmetics(CosmeticsPage.SKINS);
                    com.ghostvisuals.client.cosmetics.Cosmetics.setSkin(com.ghostvisuals.client.cosmetics.Cosmetics.defaultSource(name));
                }, null, new int[0], 0f));
            }
            for (var preset : com.ghostvisuals.client.cosmetics.Cosmetics.PRESETS) {
                all.add(new PaletteItem(preset.name(), Lang.t("Capes"), Msdf.SPARKLES, () -> {
                    openCosmetics(CosmeticsPage.CAPES);
                    com.ghostvisuals.client.cosmetics.Cosmetics.setCape(preset);
                }, null, new int[0], 0f));
            }
        }

        // options of every module ("Min delay — FakeLag"): opens the module with its settings expanded
        if (!q.isEmpty()) {
            for (Module mod : ModuleManager.getInstance().getModules()) {
                for (Setting setting : mod.getSettings()) {
                    if (!mod.isListed() && !setting.isShown()) continue;
                    all.add(new PaletteItem(setting.getName(), Lang.t("Option in ") + (mod.isListed() ? mod.getName() : Lang.t(mod.getTitle())), glyph(mod.getCategory()),
                            () -> openModuleSettings(mod), null, new int[0], 0f));
                }
            }
        }

        List<PaletteItem> out = new ArrayList<>();
        if (q.isEmpty()) {
            out.addAll(all.subList(0, Math.min(PAL_MAX, all.size())));
        } else {
            for (PaletteItem it : all) {
                String label = it.module() == null ? Lang.t(it.label()) : it.label();
                int[] m = fuzzy(label, q);
                if (m == null && (fuzzy(it.label(), q) != null
                        || fuzzy(PolishSearch.text(it.label()), q) != null)) m = new int[0];
                if (m == null) continue;
                float score = fuzzyScore(label, m) + (it.module() != null ? 0.5f : 0f);
                out.add(new PaletteItem(label, it.hint(), it.glyph(), it.action(), it.module(), m, score));
            }
            out.sort((a, b) -> Float.compare(b.score(), a.score()));
        }
        paletteItems = out.size() > PAL_MAX ? new ArrayList<>(out.subList(0, PAL_MAX)) : out;
        if (paletteSel >= paletteItems.size()) paletteSel = Math.max(0, paletteItems.size() - 1);
    }

    private void goTo(int page) {
        if (page == nav && searchQuery.isEmpty()) return;
        nav = lastNav = page;
        dropdown = null;
        searchQuery = "";
        inspect(null);
        scrollTarget = 0f;
        scrollAnim.set(0f);
        if (page == configsNav()) refreshConfigs();
        resetContent();
    }

    private void runPalette(int index) {
        if (index < 0 || index >= paletteItems.size()) return;
        PaletteItem it = paletteItems.get(index);
        closePalette();
        it.action().run();
    }

    private boolean paletteKey(int key) {
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            closePalette();
            return true;
        }
        if (key == GLFW.GLFW_KEY_BACKSPACE) {
            if (!paletteQuery.isEmpty()) {
                paletteQuery = paletteQuery.substring(0, paletteQuery.length() - 1);
                paletteSel = 0;
                rebuildPalette();
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_DOWN) {
            if (!paletteItems.isEmpty()) paletteSel = (paletteSel + 1) % paletteItems.size();
            return true;
        }
        if (key == GLFW.GLFW_KEY_UP) {
            if (!paletteItems.isEmpty()) paletteSel = (paletteSel - 1 + paletteItems.size()) % paletteItems.size();
            return true;
        }
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            runPalette(paletteSel);
            return true;
        }
        return true;
    }

    private boolean paletteClick(float mx, float my) {
        float x = palX(), y = palY(), w = PAL_W;
        float listY = y + 56f;
        if (hit(mx, my, x, listY, w, paletteItems.size() * PAL_ROW)) {
            runPalette((int) ((my - listY) / PAL_ROW));
        } else if (!hit(mx, my, x, y, w, palH())) {
            closePalette();
        }
        return true;
    }

    private void drawPalette(GuiGraphicsExtractor ctx, float mx, float my, float dt) {
        float p = paletteA.update(paletteOpen ? 1f : 0f, dt, 24f);
        if (p < 0.02f) return;

        float saved = al;
        al = p;
        Matrix3x2fStack pose = ctx.pose();

        // dim the window behind the palette
        RenderUtils.rounded(ctx, 0f, 0f, WIN_W, WIN_H, Theme.round(24f), m(0x99000000));

        float x = palX(), y = palY() + (1f - p) * 10f, w = PAL_W, h = palH();
        pose.pushMatrix();
        float cx = x + w / 2f, cy0 = y;
        pose.translate(cx, cy0);
        float k = 0.96f + 0.04f * p;
        pose.scale(k, k);
        pose.translate(-cx, -cy0);

        com.ghostvisuals.client.hud.HudStyle.surface(ctx, x, y, w, h, 14f, 0xFF191919, al);

        // input
        searchGlyph(ctx, x + 26f, y + 28f, 1.2f, m(MUTED));
        if (paletteQuery.isEmpty()) {
            RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, Lang.t("Type a module, page or action"), x + 46f, y + 28f, m(MUTED), s(14f));
        } else {
            RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, paletteQuery, x + 46f, y + 28f, m(INK), s(14f));
            if (cursorBlink < 0.5f) {
                float cwid = RenderUtils.stringWidth(Msdf.Face.MEDIUM, paletteQuery) * s(14f);
                RenderUtils.vLine(ctx, x + 47f + cwid, y + 19f, 18f, m(INK));
            }
        }
        RenderUtils.hLine(ctx, x, y + 55f, w, m(LINE));

        // rows
        float listY = y + 56f;
        float selTarget = paletteSel * PAL_ROW;
        float selY = paletteSelY.update(selTarget, dt);
        if (!paletteItems.isEmpty()) {
            RenderUtils.rounded(ctx, x + 8f, listY + 3f + selY + 9f, 2f, PAL_ROW - 24f, 1f, m(INK));
        }
        for (int i = 0; i < paletteItems.size(); i++) {
            PaletteItem it = paletteItems.get(i);
            float ry = listY + i * PAL_ROW;
            boolean over = hit(mx, my, x, ry, w, PAL_ROW);
            if (over && paletteSel != i && (Math.abs(mx - lastPalMx) > 0.5f || Math.abs(my - lastPalMy) > 0.5f)) {
                paletteSel = i;
            }
            boolean sel = i == paletteSel;
            int ink = sel ? INK : TEXT_2;
            RenderUtils.lucide(ctx, it.glyph(), x + 28f, ry + PAL_ROW / 2f, 15f, m(Theme.mix(MUTED, ink, sel ? 1f : 0.5f)));

            // label with matched letters in the accent colour
            float lx = x + 48f;
            String label = RenderUtils.clip(font, it.label(), Math.max(0f, w - 84f - RenderUtils.stringWidth(Msdf.Face.REGULAR, it.hint()) * s(11.5f)), s(13.5f));
            int[] match = it.match();
            float pen = lx;
            for (int ci = 0; ci < label.length(); ci++) {
                String ch = label.substring(ci, ci + 1);
                boolean hl = false;
                for (int mi : match) if (mi == ci) hl = true;
                RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, ch, pen, ry + PAL_ROW / 2f,
                        m(hl ? INK : ink), s(13.5f));
                pen += RenderUtils.stringWidth(Msdf.Face.MEDIUM, ch) * s(13.5f);
            }
            if (it.module() != null && it.module().isEnabled()) {
                RenderUtils.dot(ctx, pen + 10f, ry + PAL_ROW / 2f, 2.6f, m(INK));
            }
            RenderUtils.textRight(ctx, Msdf.Face.REGULAR, it.hint(), x + w - 18f, ry + PAL_ROW / 2f, m(MUTED), s(11.5f));
        }
        lastPalMx = mx;
        lastPalMy = my;

        if (paletteItems.isEmpty()) {
            RenderUtils.textCenteredX(ctx, Msdf.Face.REGULAR, Lang.t("Nothing found"), x + w / 2f, listY + 20f, m(MUTED), s(13f));
        }

        // footer
        float fy = y + h - 18f;
        RenderUtils.hLine(ctx, x, y + h - 34f, w, m(LINE));
        RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, Lang.t("Up / Down  navigate      Enter  run      Esc  close"), x + 20f, fy,
                m(MUTED), s(10.5f));
        pose.popMatrix();
        al = saved;
    }

    private float lastPalMx = -1f;
    private float lastPalMy = -1f;

    private static float easeOut(float p) {
        float q = 1f - clamp01(p);
        return 1f - q * q * q;
    }

    static float easeOutN(float t, float n) {
        return 1f - (float) Math.pow(1f - clamp01(t), n);
    }

    private static float smooth(float a, float b, float x) {
        float t = clamp01((x - a) / (b - a));
        return t * t * (3f - 2f * t);
    }

    /**
     * The menu as Voronoi shards textured with the real frame. {@code p} is 0 when assembled and 1 when
     * fully scattered; shards slide outwards from the window centre, spin a little, drop and fade.
     */
    private void drawShards(GuiGraphicsExtractor ctx, float p, boolean gathering) {
        float eased = easeOutN(p, 3f);
        float travel = height * 0.30f;
        float[] pos = new float[64];
        float[] uv = new float[64];
        for (int i = 0; i < shardN; i++) {
            float[] poly = shPoly[i];
            int n = poly.length / 2;
            if (n < 3 || n > 31) continue;
            // pieces stay solid (so the real menu is visible) and only fade out late in the flight
            float alpha = 1f - smooth(0.38f + 0.3f * (1f - shFade[i]), 1f, p);
            if (alpha <= 0.004f) continue;

            float off = eased * travel * shRadial[i];
            float ox = shDirX[i] * off;
            float oy = shDirY[i] * off + eased * eased * shDrop[i];
            float rot = eased * shSpin[i];
            float cos = (float) Math.cos(rot), sin = (float) Math.sin(rot);
            float sc = 1f - 0.12f * eased;

            for (int v = 0; v < n; v++) {
                float vx = poly[v * 2], vy = poly[v * 2 + 1];
                float rx = (vx - shCx[i]) * sc, ry = (vy - shCy[i]) * sc;
                pos[v * 2] = shCx[i] + ox + rx * cos - ry * sin;
                pos[v * 2 + 1] = shCy[i] + oy + rx * sin + ry * cos;
                uv[v * 2] = vx / width;
                uv[v * 2 + 1] = 1f - vy / height;
            }
            ShardDraw.draw(ctx, pos, uv, n, alpha, 1f);

            float edge = smooth(0.02f, 0.2f, p) * 0.55f * alpha;
            if (edge > 0.01f) {
                int ec = Theme.withAlpha(0xFFFFFFFF, edge);
                for (int v = 0; v < n; v++) {
                    int w = (v + 1) % n;
                    Sdf.line(ctx, pos[v * 2], pos[v * 2 + 1], pos[w * 2], pos[w * 2 + 1], 0.8f, ec);
                }
            }
        }
    }

    private void drawWindow(GuiGraphicsExtractor ctx) {
        float x = (WIN_W - shapeW) / 2f, y = (WIN_H - shapeH) / 2f;
        boolean full = shapeW >= WIN_W - 0.5f && shapeH >= WIN_H - 0.5f;
        float sheetH = shapeH;
        RenderUtils.shadow(ctx, x, y, shapeW, sheetH, shapeR, 32, 0, al * 0.42f);
        if (glassOn()) {
            Glass.menu(ctx, x, y, shapeW, sheetH, shapeR, Glass.tint(glassTint), al, glassBlur, glassThick);
        } else {
            float r = full ? Theme.round(24f) : Math.max(Theme.round(24f), shapeR);
            if (Theme.isBlur()) Glass.frost(ctx, x, y, shapeW, sheetH, r, al, .58f);
            else Glass.solid(ctx, x, y, shapeW, sheetH, r, al);
        }
    }

    private int navCount() { return 3 + Category.values().length; }
    private int cosmeticsNav() { return 2 + Category.values().length; }
    private int configsNav() { return navCount(); }

    private static Category navCategory(int i) {
        return i >= 2 && i < 2 + Category.values().length ? Category.values()[i - 2] : null;
    }

    private String navLabel(int i) {
        if (i == configsNav()) return Lang.t("Configs");
        if (i == cosmeticsNav()) return Lang.t("Cosmetics");
        if (i == 0) return Lang.t("Home");
        if (i == 1) return Lang.t("All");
        return Lang.t(navCategory(i).getDisplayName());
    }

    private int navGlyph(int i) {
        if (i == configsNav()) return Msdf.FOLDER;
        if (i == cosmeticsNav()) return Msdf.SPARKLES;
        if (i == 0) return Msdf.GAUGE;
        if (i == 1) return Msdf.GLOBE;
        return glyph(navCategory(i));
    }

    // One geometry for drawing the bar and for the pointer. "Along" runs through the icons, "across" is the other way.
    /** The side and the names now on screen; they follow the setting once the bar has faded out. */
    private int dockSide = Theme.bar();
    private boolean dockNames = Theme.barNames();
    private final Animation dockSwap = new Animation(1f);

    private boolean dockUpright() { return dockSide >= Theme.BAR_LEFT; }
    private float dockStep() { return !dockNames ? 52f : dockUpright() ? 56f : 66f; }
    private float dockLength() { return 22f + (navCount() + 1) * dockStep() + 24f; }
    private float dockStart() { return ((dockUpright() ? WIN_H : WIN_W) - dockLength()) / 2f; }

    private float dockAlong(int index) {
        float groupGap = (index >= 2 ? 12f : 0f) + (index == configsNav() ? 12f : 0f);
        return dockStart() + 11f + (index + 0.5f) * dockStep() + groupGap;
    }

    private float dockAcross() {
        float out = DOCK_GAP + DOCK_H / 2f;
        return switch (dockSide) {
            case Theme.BAR_TOP, Theme.BAR_LEFT -> -out;
            case Theme.BAR_RIGHT -> WIN_W + out;
            default -> WIN_H + out;
        };
    }

    private int dockHit(float mx, float my) {
        float along = dockUpright() ? my : mx, across = dockUpright() ? mx : my;
        if (Math.abs(across - dockAcross()) > DOCK_H / 2f - 5f) return -1;
        for (int i = 0; i <= configsNav(); i++) {
            if (Math.abs(along - dockAlong(i)) <= dockStep() / 2f - 1f) return i;
        }
        return -1;
    }

    private Spring dockSelection;
    private final Animation dockVisible = new Animation(1f);

    private void drawDock(GuiGraphicsExtractor ctx, float mx, float my, float dt) {
        boolean stays = dockSide == Theme.bar() && dockNames == Theme.barNames();
        float swap = dockSwap.update(stays ? 1f : 0f, dt, 24f);
        if (!stays && (swap < 0.05f || !Theme.guiAnimations())) {
            dockSide = Theme.bar();
            dockNames = Theme.barNames();
            dockSelection = null;
        }
        if (!Theme.guiAnimations()) dockSwap.set(swap = 1f);
        float show = enter(0.18f, 0.32f) * swap;
        if (show < 0.01f) return;
        float before = al;
        al *= show;
        boolean upright = dockUpright();
        float outward = dockSide == Theme.BAR_TOP || dockSide == Theme.BAR_LEFT ? -1f : 1f;
        float middle = dockAcross() + outward * 14f * (1f - show);
        float w = upright ? DOCK_H : dockLength(), h = upright ? dockLength() : DOCK_H;
        float x = upright ? middle - DOCK_H / 2f : dockStart(), y = upright ? dockStart() : middle - DOCK_H / 2f;
        float r = Theme.round(32f);
        RenderUtils.shadow(ctx, x, y, w, h, r, 18, 0, al * 0.46f);
        if (glassOn()) Glass.menu(ctx, x, y, w, h, r, Glass.tint(Glass.TINT), al, Glass.BLUR, 9f);
        else if (Theme.isBlur()) Glass.frost(ctx, x, y, w, h, r, al, .58f);
        else Glass.solid(ctx, x, y, w, h, r, al);
        int over = paletteOpen || popup.isOpen() || ctxOpen || accountOpen ? -1 : dockHit(mx, my);
        float want = dockAlong(nav);
        if (dockSelection == null) dockSelection = new Spring(want, 430f, 35f);
        if (!Theme.guiAnimations()) dockSelection.set(want);
        float pos = dockSelection.update(want, dt);
        float active = dockVisible.update(searchQuery.isEmpty() ? 1f : 0f, dt, 20f);
        float stretch = Math.min(5f, Math.abs(want - pos) * 0.05f);
        int marker = m(Theme.mulAlpha(Theme.highlight(), active));
        // the marker sits on the edge away from the names: below the icons, or beside them on an upright bar
        if (upright) RenderUtils.rounded(ctx, middle + outward * (dockNames ? 27f : 22f) - 2f, pos - 2f - stretch, 4f, 4f + 2f * stretch, 2f, marker);
        else RenderUtils.rounded(ctx, pos - 2f - stretch, middle + (dockNames ? 22f : 17f), 4f + 2f * stretch, 4f, 2f, marker);
        for (int i = 0; i <= configsNav(); i++) {
            float along = dockAlong(i);
            if (i == 2 || i == configsNav()) {
                float line = along - dockStep() / 2f - 6f;
                if (upright) RenderUtils.hLine(ctx, middle - 10f, line, 20f, m(LINE_HI));
                else RenderUtils.vLine(ctx, line, middle - 10f, 20f, m(LINE_HI));
            }
            float hv = anim("dock" + i, over == i, dt);
            float selected = active * (1f - smooth(8f, 22f, Math.abs(pos - along)));
            int color = Theme.mix(Theme.mix(0xFFA8A8A8, INK, hv), Theme.highlight(), selected);
            float cx = upright ? middle : along, cy = upright ? along : middle;
            float lift = upright ? 0f : hv * 2f + selected * 2f;
            float grow = Math.max(hv, selected) * 3f;
            if (dockNames) {
                RenderUtils.lucide(ctx, navGlyph(i), cx, cy - 9f - lift * 0.5f, 17f + grow * 0.6f, m(color));
                RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, navLabel(i), cx, cy + 11f, m(color), s(10f));
            } else {
                RenderUtils.lucide(ctx, navGlyph(i), cx, cy - lift, 19f + grow, m(color));
            }
        }
        if (over >= 0 && !dockNames) {
            String name = navLabel(over);
            float tw = RenderUtils.stringWidth(Msdf.Face.MEDIUM, name) * s(12f) + 24f;
            float along = dockAlong(over);
            float tx = !upright ? along - tw / 2f : dockSide == Theme.BAR_LEFT ? x + w + 10f : x - 10f - tw;
            float ty = upright ? along - 13.5f : dockSide == Theme.BAR_TOP ? y + h + 10f : y - 37f;
            com.ghostvisuals.client.hud.HudStyle.surface(ctx, tx, ty, tw, 27f, 13.5f, 0xF5121212, al);
            RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, name, tx + tw / 2f, ty + 13.5f, m(INK), s(12f));
        }
        al = before;
    }

    private String currentTitle() {
        return searchQuery.isEmpty() ? navLabel(nav) : Lang.t("Search results");
    }

    private void drawTopBar(GuiGraphicsExtractor ctx, float mx, float my, float dt) {
        float cy = 40f;
        GhostMark.draw(ctx, 52f, cy, since(openStart) / 700f, m(Theme.highlight()), al, Theme.guiAnimations());
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, Lang.t("Ghost"), 75f, cy, m(INK), s(17f));
        {
            float cx = WIN_W - PAD - 18f;
            float hover = anim("moreHover", hit(mx, my, cx - 18f, cy - 18f, 36f, 36f), dt);
            float turn = anim("dots", ctxOpen || popup.isOpen(), dt);
            Matrix3x2fStack pose = ctx.pose();
            pose.pushMatrix();
            pose.translate(cx, cy);
            pose.rotate((float) (Math.PI / 2) * turn);
            RenderUtils.lucide(ctx, Msdf.MORE, 0f, 0f, 18f + 2f * hover,
                    m(Theme.mix(Theme.mix(TEXT_2, INK, hover), Theme.highlight(), turn)));
            pose.popMatrix();
        }
        String title = isHomeView() ? java.time.LocalTime.now().format(CLOCK_FORMAT) : currentTitle();
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, title, PAD + 9f, 112f, m(INK), s(42f));
        float after = PAD + 28f + RenderUtils.stringWidth(Msdf.Face.MEDIUM, title) * s(42f);
        if (isHomeView()) {
            Minecraft mc = Minecraft.getInstance();
            String where = mc.getCurrentServer() != null ? mc.getCurrentServer().ip
                    : (mc.level != null ? Lang.t("Singleplayer") : Lang.t("Not in a world"));
            String nick = mc.getUser() != null ? mc.getUser().getName() : Lang.t("Player");
            RenderUtils.textRight(ctx, Msdf.Face.MEDIUM, nick, WIN_W - PAD - 12f, 102f, m(INK), s(16f));
            RenderUtils.textRight(ctx, Msdf.Face.REGULAR, RenderUtils.clip(font, where, 310f, s(12f)),
                    WIN_W - PAD - 12f, 123f, m(TEXT_2), s(12f));
            RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, java.time.LocalDate.now().format(Lang.polish() ? PL_DATE : DATE_FORMAT), after, 121f, m(TEXT_2), s(14f));
        } else if (isCosmeticsView()) {
            RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, Lang.t("Only you see them"), after, 121f, m(TEXT_2), s(14f));
            cosmetics.drawTabs(ctx, mx, my, dt);
        } else if (!isConfigsView()) {
            int enabled = 0;
            for (CardLayout card : cards) if (card.module.isEnabled()) enabled++;
            RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, enabled + Lang.t(" active"), after, 121f, m(TEXT_2), s(14f));
            drawFilterChips(ctx, mx, my, dt);
        } else {
            RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, Lang.t("One config holds all your modules, HUD and colors"),
                    after, 121f, m(TEXT_2), s(14f));
        }

        // search
        float sx = searchX(), sy = searchY();
        boolean hovered = hit(mx, my, sx, sy, SEARCH_W, SEARCH_H);
        float sv = searchAnim.update((hovered || searchFocused) ? 1f : 0f, dt, 22f);
        RenderUtils.rounded(ctx, sx, sy, SEARCH_W, SEARCH_H, SEARCH_H / 2f, m(solidMode() ? 0xFF1C1C1F : 0x33000000));
        if (solidMode()) RenderUtils.border(ctx, sx, sy, SEARCH_W, SEARCH_H, SEARCH_H / 2f, m(Theme.mix(0x00FFFFFF, 0x30FFFFFF, sv)));
        float scy = sy + SEARCH_H / 2f;
        searchGlyph(ctx, sx + 16f, scy, 1.05f, m(Theme.mix(MUTED, INK, sv)));
        if (searchQuery.isEmpty()) {
            RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, Lang.t("Search modules"), sx + 32f, scy, m(MUTED), s(12.5f));
            RenderUtils.textRight(ctx, Msdf.Face.REGULAR, "Ctrl F", sx + SEARCH_W - 10f, scy, m(Theme.mulAlpha(MUTED, 0.8f)), s(10.5f));
        } else {
            String clipped = RenderUtils.clip(font, searchQuery, SEARCH_W - 64f, s(12.5f));
            RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, clipped, sx + 32f, scy, m(INK), s(12.5f));
            clearGlyph(ctx, sx + SEARCH_W - 14f, scy, m(MUTED));
        }
        if (searchFocused && cursorBlink < 0.5f) {
            float curX = sx + 32f + RenderUtils.stringWidth(Msdf.Face.MEDIUM, searchQuery) * s(12.5f) + 1f;
            if (curX < sx + SEARCH_W - 30f) {
                RenderUtils.vLine(ctx, curX, scy - 7f, 14f, m(INK));
            }
        }
    }

    // ── Content ───────────────────────────────────────────────────────

    private static final String[] FILTERS = {"All", "Enabled", "Disabled"};
    private static final float CHIPS_W = 218f;

    private float chipsX() {
        return WIN_W - PAD - CHIPS_W - 6f;
    }

    private void drawFilterChips(GuiGraphicsExtractor ctx, float mx, float my, float dt) {
        float x = chipsX(), y = 97f, w = CHIPS_W, h = SEARCH_H;
        float seg = (w - 4f) / FILTERS.length;
        float pos = filterAnim.update(filter, dt, 20f);
        RenderUtils.dot(ctx, x + 2f + (pos + 0.5f) * seg, y + h - 1f, 1.8f, m(Theme.highlight()));
        for (int i = 0; i < FILTERS.length; i++) {
            float close = clamp01(1f - Math.abs(pos - i));
            boolean over = hit(mx, my, x + 2f + seg * i, y, seg, h);
            int ink = Theme.mix(MUTED, INK, Math.max(close, over ? 0.6f : 0f));
            RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, Lang.t(FILTERS[i]), x + 2f + seg * (i + 0.5f), y + h / 2f, m(ink), s(Lang.polish() ? 11f : 13f));
        }
    }

    private void drawContent(GuiGraphicsExtractor ctx, float mx, float my, float dt) {
        ctx.enableScissor(Math.round(gridX - 4f), Math.round(LIST_TOP - 4f),
                Math.round(gridX + gridW + 4f), Math.round(LIST_BOTTOM));

        if (isHomeView()) {
            drawHome(ctx, mx, my, dt);
        } else if (isConfigsView()) {
            drawConfigs(ctx, mx, my, dt);
        } else if (isCosmeticsView()) {
            cosmetics.draw(ctx, mx, my, dt);
        } else if (cards.isEmpty()) {
            RenderUtils.textCenteredX(ctx, Msdf.Face.REGULAR,
                    filter != 0 ? Lang.t("No matches. Set the filter to All to see more modules.") : Lang.t("No modules found"),
                    gridX + gridW / 2f, LIST_TOP + 60f, m(MUTED), s(12.5f));
        } else {
            int idx = 0;
            float baseAl = al;
            for (CardLayout card : cards) {
                int order = idx++;
                if (card.y + card.h < LIST_TOP - 8f || card.y > LIST_BOTTOM + 8f) continue;
                float ce2 = !Theme.guiAnimations() ? 1f : easeOutN(clamp01((since(contentNanos) - Math.min(order / Theme.columns(), 8) * 23f) / 260f), 3f);
                if (ce2 < 0.999f) {
                    al = baseAl * ce2;
                    ctx.pose().pushMatrix();
                    ctx.pose().translate(0f, 10f * (1f - ce2));
                    drawCard(ctx, card, mx, my, dt);
                    ctx.pose().popMatrix();
                    al = baseAl;
                } else {
                    drawCard(ctx, card, mx, my, dt);
                }
            }
        }

        if (maxScroll > 0.5f && !glassOn() && !Theme.isBlur()) {
            int solid = Glass.solidFill();
            if (scrollAnim.get() > 2f) {
                RenderUtils.roundedGradient(ctx, gridX - 4f, LIST_TOP - 4f, gridW + 8f, 26f, 0f,
                        m(solid), m(Theme.withAlpha(solid, 0f)));
            }
            if (scrollAnim.get() < maxScroll - 2f) {
                RenderUtils.roundedGradient(ctx, gridX - 4f, LIST_BOTTOM - 26f, gridW + 8f, 26f, 0f,
                        m(Theme.withAlpha(solid, 0f)), m(solid));
            }
        }

        ctx.disableScissor();

        float listH = LIST_BOTTOM - LIST_TOP;
        if (maxScroll > 0.5f) {
            float frac = listH / (listH + maxScroll);
            float barH = Math.max(32f, listH * frac);
            float barY = LIST_TOP + (listH - barH) * clamp01(scrollAnim.get() / maxScroll);
            RenderUtils.rounded(ctx, WIN_W - 8f, barY, 3f, barH, 1.5f, m(Theme.withAlpha(0xFFFFFFFF, 0.14f)));
        }
    }

    boolean solidMode() {
        return !glassOn() && !Theme.isBlur();
    }

    void moduleShadow(GuiGraphicsExtractor ctx, float x, float y, float w, float h) {
        moduleShadow(ctx, x, y, w, h, 0f, 0f);
    }

    void moduleShadow(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float hover, float on) {
        if (solidMode()) {
            // Solid has nothing to see through, so its tiles are plain and one step lighter than the window.
            Glass.solidCard(ctx, x + 3f, y + 3f, w - 6f, h - 6f, Math.min(14f, h * 0.30f), hover, on, al);
            return;
        }
        // Feathered recess: no perimeter stroke or hover-dependent fill.
        float feather = Math.min(12f, h * 0.24f);
        int top = m(glassOn() ? 0x28000000 : 0x0BFFFFFF);
        int bottom = m(glassOn() ? 0x15000000 : 0x05FFFFFF);
        Sdf.draw(ctx, x + 3f, y + 3f, w - 6f, h - 6f, h * 0.30f, 0f, feather, top, bottom);
    }

    private final Map<Module, String> labels = new IdentityHashMap<>();

    private String displayName(Module module) {
        return labels.computeIfAbsent(module, mod -> mod.isListed() ? mod.getName().replaceAll("(?<=[a-z])(?=[A-Z])", " ") : Lang.t(mod.getTitle()));
    }

    private static String shortDescription(Module module) {
        return switch (module.getName()) {
            case "HUD" -> Lang.t("Arrange overlays and the island");
            default -> Lang.t(module.getDescription());
        };
    }

    private void drawCard(GuiGraphicsExtractor ctx, CardLayout card, float mx, float my, float dt) {
        Module module = card.module;
        boolean hovered = card.contains(mx, my) && my <= card.y + CARD_H;
        float hv = hoverAnims.computeIfAbsent(module, k -> new Animation(0f)).update(hovered ? 1f : 0f, dt, 22f);
        float tg = toggleAnims.computeIfAbsent(module, k -> new Animation(module.isEnabled() ? 1f : 0f))
                .update(module.isEnabled() ? 1f : 0f, dt, 20f);

        float x = card.x, y = card.y, w = card.w, h = card.h;
        moduleShadow(ctx, x, y, w, CARD_H, hv, tg);
        boolean blocked = module.isRisky() && com.ghostvisuals.client.module.SafeMode.isOn();
        if (blocked) {
            float edge = solidMode() ? 3f : 0f;
            RenderUtils.rounded(ctx, x + edge, y + edge, w - edge * 2f, CARD_H - edge * 2f, 14f, m(0xB93C2B10));
            RenderUtils.rounded(ctx, x + 7f, y + 15f, 2f, CARD_H - 30f, 1f, m(0xFFFFCF51));
        }
        float midY = y + CARD_H / 2f;
        float toggleX = x + w - 14f - TOGGLE_W;
        float textX = x + 18f, textW = toggleX - 16f - textX;
        String name = RenderUtils.clip(font, displayName(module), textW, s(16f));
        String q = searchQuery.trim().toLowerCase(Locale.ROOT);
        String match = q.isEmpty() || module.getName().toLowerCase(Locale.ROOT).contains(q) ? null : matchingSetting(module, q);
        String used = module.isRisky() ? com.ghostvisuals.client.module.SafeMode.usage(module) : null;
        String desc = RenderUtils.clip(font, used != null ? used : blocked ? Lang.t("Blocked by Safe Mode") : match == null ? shortDescription(module) : Lang.t("Option: ") + match, w - 36f, s(12f));
        float nameY = desc.isEmpty() ? midY : midY - 11f;
        drawName(ctx, name, textX, nameY, m(INK));
        RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, desc, textX, midY + 12f, m(blocked || used != null ? 0xFFFFD65A : match == null ? MUTED : INK), s(12f));
        if (module.getKey() != GLFW.GLFW_KEY_UNKNOWN && module.getKey() != 0) {
            String key = Lang.t(module.getKeyName());
            float kx = textX + RenderUtils.stringWidth(Msdf.Face.MEDIUM, name) * s(16f) + 10f;
            float kw = RenderUtils.stringWidth(Msdf.Face.MEDIUM, key) * s(10f) + 12f;
            if (kx + kw <= textX + textW) {
                RenderUtils.rounded(ctx, kx, nameY - 8f, kw, 16f, 5f, m(0x33000000));
                RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, key, kx + kw / 2f, nameY, m(TEXT_2), s(10f));
            }
        }

        switchControl(ctx, toggleX, midY - 10f - TOGGLE_H / 2f, tg);
    }

    void inspect(Module module) {
        expandedModule = module;
        bindingModule = null;
        bindingKey = null;
        dropdown = null;
        draggedSlider = null;
        draggedHue = null;
        endHex();
        if (module != null) {
            searchFocused = configInputFocused = false;
            if (module != sheetModule) sheetA.set(0f);
            sheetModule = module;
            sheetTarget = 0f;
            sheetScroll.set(0f);
        }
    }

    /** Highlight search matches without introducing another colour. */
    private void drawName(GuiGraphicsExtractor ctx, String name, float x, float cy, int color) {
        String q = searchQuery.trim().toLowerCase(Locale.ROOT);
        int at = q.isEmpty() ? -1 : name.toLowerCase(Locale.ROOT).indexOf(q);
        if (at < 0) {
            RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, name, x, cy, color, s(16f));
            return;
        }
        String a = name.substring(0, at), b = name.substring(at, at + q.length()), c = name.substring(at + q.length());
        float wa = RenderUtils.stringWidth(Msdf.Face.MEDIUM, a) * s(16f);
        float wb = RenderUtils.stringWidth(Msdf.Face.MEDIUM, b) * s(16f);
        RenderUtils.hLine(ctx, x + wa, cy + 10f, wb, m(TEXT_2));
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, a, x, cy, color, s(16f));
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, b, x + wa, cy, m(INK), s(16f));
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, c, x + wa + wb, cy, color, s(16f));
    }

    private void drawRow(GuiGraphicsExtractor ctx, Module module, RowHit row, float x, float y, float w,
                         float mx, float my, float expand) {
        float a = clamp01(expand * 1.5f - 0.3f);
        float lab = s(12.5f);

        if (row.setting instanceof BooleanSetting bool) {
            float cy = y + row.h / 2f;
            RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, RenderUtils.clip(font, Lang.t(bool.getName()), w - TOGGLE_W - 8f, lab), x, cy, m(Theme.mulAlpha(TEXT_2, a)), lab);
            switchControl(ctx, x + w - TOGGLE_W, cy - TOGGLE_H / 2f, bool.get() ? 1f : 0f);
            return;
        }

        if (row.setting instanceof NumberSetting number) {
            float top = y + 10f;
            RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, RenderUtils.clip(font, Lang.t(number.getName()), w - RenderUtils.stringWidth(Msdf.Face.MEDIUM, number.display()) * lab - 8f, lab), x, top, m(Theme.mulAlpha(TEXT_2, a)), lab);
            RenderUtils.textRight(ctx, Msdf.Face.MEDIUM, number.display(), x + w, top, m(Theme.mulAlpha(INK, a)), lab);
            float ty = y + 25f;
            float p = clamp01(number.percent());
            RenderUtils.rounded(ctx, x, ty + 1f, w, 2f, 1f, m(TRACK_OFF));
            RenderUtils.rounded(ctx, x, ty + 1f, Math.max(2f, w * p), 2f, 1f, m(Theme.highlight()));
            RenderUtils.dot(ctx, x + w * p, ty + 2f, 5f, m(INK));
            return;
        }

        if (row.setting instanceof ColorSetting color) {
            drawColorRow(ctx, color, x, y, w, a, lab);
            return;
        }

        if (row.setting instanceof BindSetting) {
            float cy = y + row.h / 2f;
            RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, Lang.t("Keybind"), x, cy, m(Theme.mulAlpha(TEXT_2, a)), lab);

            float segW = 116f, keyW = 60f;
            float segX = x + w - segW;
            float keyX = segX - 8f - keyW;
            boolean listening = bindingModule == module;

            boolean keyOver = hit(mx, my, keyX, cy - 11f, keyW, 22f);
            RenderUtils.hLine(ctx, keyX + 8f, cy + 10f, keyW - 16f, m(keyOver || listening ? INK : LINE_HI));
            String keyName = listening ? "..." : (module.getKey() == GLFW.GLFW_KEY_UNKNOWN || module.getKey() == 0
                    ? Lang.t("None") : Lang.t(module.getKeyName()));
            RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, RenderUtils.clip(font, keyName, keyW - 10f, s(11f)),
                    keyX + keyW / 2f, cy, m(listening ? INK : Theme.mulAlpha(INK, a)), s(11f));

            // Hold | Toggle, the active half is highlighted
            boolean toggle = module.getBindMode() == Module.BindMode.TOGGLE;
            float sel = anims.computeIfAbsent("bind" + module.getName(), k -> new Animation(toggle ? 1f : 0f))
                    .update(toggle ? 1f : 0f, frameDt, 22f);
            float half = (segW - 4f) / 2f;
            RenderUtils.rounded(ctx, segX + 2f + half * (sel + 0.5f) - 6f, cy + 8f, 12f, 1f, 0.5f, m(INK));
            RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, Lang.t("Hold"), segX + 2f + half / 2f, cy,
                    m(Theme.mix(INK, MUTED, sel)), s(11f));
            RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, Lang.t("Toggle"), segX + 2f + half * 1.5f, cy,
                    m(Theme.mix(MUTED, INK, sel)), s(11f));
            return;
        }

        if (row.setting instanceof com.ghostvisuals.client.module.setting.KeySetting keySetting) {
            float cy = y + row.h / 2f;
            RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, RenderUtils.clip(font, Lang.t(keySetting.getName()), w - 64f, lab), x, cy, m(Theme.mulAlpha(TEXT_2, a)), lab);
            float keyW = 60f, keyX = x + w - keyW;
            boolean listening = bindingKey == keySetting;
            boolean over = hit(mx, my, keyX, cy - 11f, keyW, 22f);
            RenderUtils.hLine(ctx, keyX + 8f, cy + 10f, keyW - 16f, m(over || listening ? INK : LINE_HI));
            String keyName = listening ? "..." : keyLabel(keySetting.get());
            RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, RenderUtils.clip(font, keyName, keyW - 10f, s(11f)),
                    keyX + keyW / 2f, cy, m(listening ? INK : Theme.mulAlpha(INK, a)), s(11f));
            return;
        }

        if (row.setting instanceof ActionSetting action) {
            float cy = y + row.h / 2f;
            RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, RenderUtils.clip(font, Lang.t(action.getName()), w - 96f, lab), x, cy, m(Theme.mulAlpha(TEXT_2, a)), lab);
            float bw = 92f;
            float bx = x + w - bw;
            boolean over = hit(mx, my, bx, cy - 11f, bw, 22f);
            RenderUtils.hLine(ctx, bx + 8f, cy + 12f, bw - 16f, m(over ? INK : LINE_HI));
            RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, RenderUtils.clip(font, Lang.t(action.label()), bw - 8f, lab), bx + bw / 2f, cy,
                    m(Theme.mulAlpha(INK, a)), lab);
            return;
        }

        if (row.setting instanceof ModeSetting mode) {
            float cy = y + row.h / 2f;
            RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, RenderUtils.clip(font, Lang.t(mode.getName()), w - Math.min(116f, w * 0.50f), lab), x, cy, m(Theme.mulAlpha(TEXT_2, a)), lab);
            float boxW = Math.min(116f, w * 0.50f);
            float boxX = x + w - boxW;
            boolean openNow = mode == dropdown;
            boolean over = hit(mx, my, boxX, cy - 11f, boxW, 22f);
            // a long value may use all the space the name leaves free
            float room = Math.max(boxW - 24f, w - RenderUtils.stringWidth(Msdf.Face.MEDIUM, Lang.t(mode.getName())) * lab - 34f);
            String value = RenderUtils.clip(font, Lang.t(mode.get()), room, lab);
            RenderUtils.textRight(ctx, Msdf.Face.MEDIUM, value, x + w - 22f, cy, m(Theme.mulAlpha(INK, a)), lab);
            // caret (points up while the list is open)
            float cxr = boxX + boxW - 6f;
            float dir = openNow ? -1f : 1f;
            RenderUtils.line(ctx, cxr - 3.5f, cy - 1.5f * dir, cxr, cy + 1.8f * dir, m(over ? INK : TEXT_2));
            RenderUtils.line(ctx, cxr, cy + 1.8f * dir, cxr + 3.5f, cy - 1.5f * dir, m(over ? INK : TEXT_2));
        }
    }

    private static final float HEX_W = 74f, HEX_H = 18f;
    private static final float SWATCH_STEP = 18f;

    private static float hueAt(ColorSetting color) {
        return color.choices().length * SWATCH_STEP + 6f;
    }

    /** Name and picked colour on top; below: automatic, rainbow, white, black and a hue bar. */
    private void drawColorRow(GuiGraphicsExtractor ctx, ColorSetting color, float x, float y, float w, float a, float lab) {
        float top = y + 10f, cy = y + 29f;
        int value = color.get();
        int auto = color.auto(Theme.highlight());
        String text = value == ColorSetting.AUTO ? String.format("#%06X", auto & 0xFFFFFF) : value == ColorSetting.RAINBOW ? Lang.t("Rainbow")
                : String.format("#%06X", value);
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, RenderUtils.clip(font, Lang.t(color.getName()), w - 72f, lab), x, top, m(Theme.mulAlpha(TEXT_2, a)), lab);
        // the hex code: click it and type or paste a colour
        boolean typing = hexTarget == color;
        float fx = x + w - HEX_W, fy = top - HEX_H / 2f;
        RenderUtils.rounded(ctx, fx, fy, HEX_W, HEX_H, 6f, m(Theme.mulAlpha(0x33000000, a)));
        RenderUtils.border(ctx, fx, fy, HEX_W, HEX_H, 6f, m(Theme.mulAlpha(typing ? Theme.highlight() : 0x2EFFFFFF, a)), 1f);
        if (typing) {
            String shown = "#" + hexInput;
            float tw = RenderUtils.stringWidth(Msdf.Face.MEDIUM, shown) * s(12f);
            if (hexFresh) RenderUtils.rounded(ctx, fx + 7f, fy + 3.5f, tw + 4f, HEX_H - 7f, 3f, m(Theme.mulAlpha(0x40FFFFFF, a)));
            RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, shown, fx + 9f, top, m(Theme.mulAlpha(INK, a)), s(12f));
            if (cursorBlink < 0.5f) RenderUtils.vLine(ctx, fx + 10.5f + tw, top - 5.5f, 11f, m(INK));
        } else {
            RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, text, fx + HEX_W / 2f, top, m(Theme.mulAlpha(INK, a)), s(12f));
        }

        int[] choices = color.choices();
        for (int i = 0; i < choices.length; i++) {
            float cx = x + 8f + i * SWATCH_STEP;
            // the picked one gets a thin ring with a gap around it
            if (value == choices[i]) RenderUtils.border(ctx, cx - 8f, cy - 8f, 16f, 16f, 8f, m(INK), 1.3f);
            if (choices[i] == ColorSetting.RAINBOW) {
                Sdf.drawStops(ctx, cx - 5.5f, cy - 5.5f, 11f, 11f, 5.5f, hueStops());
            } else {
                RenderUtils.dot(ctx, cx, cy, 5.5f, m(0xFF000000 | (choices[i] == ColorSetting.AUTO ? auto : choices[i])));
                if (choices[i] == ColorSetting.AUTO) {
                    RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, "A", cx, cy,
                            m(luminance(auto) > 150 ? 0xFF101216 : 0xFFFFFFFF), s(8f));
                }
            }
            if (choices[i] == 0) RenderUtils.border(ctx, cx - 5.5f, cy - 5.5f, 11f, 11f, 5.5f, m(0x73FFFFFF), 1f);
        }

        float bx = x + hueAt(color), bw = w - hueAt(color);
        Sdf.drawStops(ctx, bx, cy - 4f, bw, 8f, 4f, hueStops());
        if (value > 0 && value != 0xFFFFFF) {
            float[] hsb = java.awt.Color.RGBtoHSB(value >> 16 & 255, value >> 8 & 255, value & 255, null);
            float kx = bx + bw * clamp01(hsb[0]);
            RenderUtils.shadow(ctx, kx - 7f, cy - 7f, 14f, 14f, 7f, 3, 0x000000, 0.4f * a);
            RenderUtils.dot(ctx, kx, cy, 7f, m(INK));
            RenderUtils.dot(ctx, kx, cy, 5f, m(0xFF000000 | value));
        }
    }

    private void startHex(ColorSetting color) {
        hexTarget = color;
        int value = color.get() < 0 ? color.auto(Theme.highlight()) & 0xFFFFFF : color.get();
        hexInput = String.format("%06X", value);
        hexFresh = true;
    }

    /** Leaves the field; a short code such as F80 counts as well. */
    private void endHex() {
        if (hexTarget != null && !hexFresh && ColorSetting.parseHex(hexInput) >= 0) hexTarget.set(ColorSetting.parseHex(hexInput));
        hexTarget = null;
    }

    private void typeHex(String text) {
        String digits = text.replaceAll("[^0-9a-fA-F]", "").toUpperCase(Locale.ROOT);
        if (digits.isEmpty()) return;
        String next = (hexFresh ? "" : hexInput) + digits;
        hexInput = next.length() > 6 ? next.substring(0, 6) : next;
        hexFresh = false;
        if (hexInput.length() == 6) hexTarget.set(ColorSetting.parseHex(hexInput));
    }

    private void hexKey(int key, boolean control) {
        var keyboard = Minecraft.getInstance().keyboardHandler;
        if (control && key == GLFW.GLFW_KEY_V) {
            String clip = keyboard.getClipboard();
            int rgb = clip == null ? -1 : ColorSetting.parseHex(clip);
            if (rgb >= 0) {
                hexFresh = true;
                typeHex(String.format("%06X", rgb));
            }
        } else if (control && key == GLFW.GLFW_KEY_C) {
            keyboard.setClipboard("#" + hexInput);
        } else if (control && key == GLFW.GLFW_KEY_A) {
            hexFresh = true;
        } else if (key == GLFW.GLFW_KEY_BACKSPACE || key == GLFW.GLFW_KEY_DELETE) {
            hexInput = hexFresh || hexInput.isEmpty() ? "" : hexInput.substring(0, hexInput.length() - 1);
            hexFresh = false;
        } else if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER || key == GLFW.GLFW_KEY_ESCAPE) {
            endHex();
        }
    }

    private static int luminance(int rgb) {
        return ((rgb >> 16 & 255) * 3 + (rgb >> 8 & 255) * 6 + (rgb & 255)) / 10;
    }

    /** The six corners of the colour circle and red again; in between them the hues change linearly. */
    private int[] hueStops() {
        int[] stops = new int[7];
        for (int i = 0; i < stops.length; i++) stops[i] = m(0xFF000000 | ColorSetting.hueColor(i / 6f));
        return stops;
    }

    // ═════════════════════════════════════════════════════════════════
    // Module settings window
    // ═════════════════════════════════════════════════════════════════

    /** Height of all setting tiles together. */
    private static float sheetBody(Module module) {
        float h = 0f;
        for (RowHit row : buildRows(module)) h += row.h + TILE_PAD * 2f + TILE_GAP;
        return h - TILE_GAP;
    }

    /** Space under the tiles: the padding, and the credit lines of modules that have them. */
    private static float sheetFoot(Module module) {
        return SHEET_PAD + (module.getCredit().isEmpty() ? 0f : 5f + 15f * module.getCredit().split("\n").length);
    }

    /** x, y, width, height; centred in the menu window and no taller than it. */
    private float[] sheetRect() {
        float h = Math.min(WIN_H - 32f, SHEET_HEAD + sheetBody(sheetModule) + sheetFoot(sheetModule));
        return new float[]{(WIN_W - SHEET_W) / 2f, (WIN_H - h) / 2f, SHEET_W, h};
    }

    private float sheetLimit() {
        return Math.max(0f, sheetBody(sheetModule) - (sheetRect()[3] - SHEET_HEAD - sheetFoot(sheetModule)));
    }

    private void drawSheet(GuiGraphicsExtractor ctx, float mx, float my, float alpha, float dt) {
        if (sheetModule == null) return;
        boolean open = expandedModule != null;
        float fade = sheetA.update(open ? 1f : 0f, dt, 20f);
        if (!Theme.guiAnimations()) fade = open ? 1f : 0f;
        if (!open && fade < 0.03f) {
            sheetModule = null;
            return;
        }
        Module module = sheetModule;
        float[] r = sheetRect();
        float x = r[0], y = r[1], w = r[2], h = r[3];
        sheetTarget = clamp(sheetTarget, 0f, sheetLimit());
        float scroll = sheetScroll.update(sheetTarget, dt, 24f);

        al = alpha * clamp01(fade);
        boolean glass = glassOn();
        RenderUtils.rounded(ctx, 0f, 0f, WIN_W, WIN_H, Theme.round(24f), m(glass ? 0x66000000 : 0x99000000));
        var pose = ctx.pose();
        pose.pushMatrix();
        float k = 0.94f + 0.06f * clamp01(fade);
        pose.translate(WIN_W / 2f, WIN_H / 2f);
        pose.scale(k, k);
        pose.translate(-WIN_W / 2f, -WIN_H / 2f);
        RenderUtils.shadow(ctx, x, y, w, h, 18f, 30, 0x000000, 0.6f * al);
        if (glass) {
            // the same liquid glass as the main window: blurred, refracting, with a bright rim
            Glass.menu(ctx, x, y, w, h, Theme.round(32f), Glass.tint(Glass.TINT), al, Glass.BLUR, 18f);
        } else if (Theme.isBlur()) {
            Glass.frost(ctx, x, y, w, h, 18f, al, .62f);
        } else {
            Glass.solid(ctx, x, y, w, h, 18f, al);
        }

        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, displayName(module), x + 22f, y + 28f, m(INK), s(18f));
        RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, RenderUtils.clip(font, shortDescription(module), w - 130f, s(11.5f)),
                x + 22f, y + 51f, m(MUTED), s(11.5f));
        switchControl(ctx, x + w - 96f, y + 28f - TOGGLE_H / 2f, module.isEnabled() ? 1f : 0f);
        float cx = x + w - 30f, cy = y + 28f;
        RenderUtils.dot(ctx, cx, cy, 13f, m(hit(mx, my, cx - 14f, cy - 14f, 28f, 28f) ? 0x30FFFFFF : 0x14FFFFFF));
        RenderUtils.lucide(ctx, Msdf.CROSS, cx, cy, 13f, m(INK));

        float top = y + SHEET_HEAD, bottom = y + h - sheetFoot(module);
        // a little wider than the tiles: the clip works in whole pixels and would cut the edge of the last one
        float clipTop = top - 4f, clipBottom = bottom + (module.getCredit().isEmpty() ? 8f : 4f);
        ctx.enableScissor(Math.round(x), Math.round(clipTop), Math.round(x + w), Math.round(clipBottom));
        float ty = top - scroll;
        for (RowHit row : buildRows(module)) {
            float th = row.h + TILE_PAD * 2f;
            if (ty + th > clipTop && ty < clipBottom) {
                if (glass) {
                    Sdf.draw(ctx, x + SHEET_PAD, ty, w - SHEET_PAD * 2f, th, 14f, 0f, 1f, m(0x30000000), m(0x1C000000));
                } else {
                    RenderUtils.rounded(ctx, x + SHEET_PAD, ty, w - SHEET_PAD * 2f, th, 10f, m(0x14FFFFFF));
                }
                drawRow(ctx, module, row, x + SHEET_PAD + 14f, ty + TILE_PAD, w - SHEET_PAD * 2f - 28f, mx, my, 1f);
            }
            ty += th + TILE_GAP;
        }
        float limit = sheetLimit();
        if (!glass && !Theme.isBlur()) {
            int solid = Glass.solidFill(), clear = Theme.withAlpha(solid, 0f);
            if (scroll > 2f) RenderUtils.roundedGradient(ctx, x + 4f, clipTop, w - 14f, 18f, 0f, m(solid), m(clear));
            if (scroll < limit - 2f) RenderUtils.roundedGradient(ctx, x + 4f, clipBottom - 22f, w - 14f, 22f, 0f, m(clear), m(solid));
        }
        ctx.disableScissor();
        if (!module.getCredit().isEmpty()) {
            String[] credits = module.getCredit().split("\n");
            for (int i = 0; i < credits.length; i++) {
                RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, credits[i], x + 22f, y + h - 17f - 15f * (credits.length - 1 - i), m(MUTED), s(10.5f));
            }
        }
        if (limit > 0f) {
            float view = bottom - top, thumb = view * view / (view + limit);
            RenderUtils.rounded(ctx, x + w - 8f, top + (view - thumb) * clamp01(scroll / limit), 3f, thumb, 1.5f, m(0x50FFFFFF));
        }
        pose.popMatrix();
    }

    /** The window takes every click while it is open; one outside closes it. */
    private void sheetClick(float mx, float my, int button) {
        float[] r = sheetRect();
        float x = r[0], y = r[1], w = r[2], h = r[3];
        if (!hit(mx, my, x, y, w, h) || (button == 0 && hit(mx, my, x + w - 44f, y + 14f, 28f, 28f))) {
            inspect(null);
            return;
        }
        if (button == 0 && hit(mx, my, x + w - 102f, y + 16f, TOGGLE_W + 12f, 24f)) {
            expandedModule.toggle();
            return;
        }
        if (my < y + SHEET_HEAD || my > y + h - sheetFoot(expandedModule)) return;
        float ty = y + SHEET_HEAD - sheetScroll.get();
        for (RowHit row : buildRows(expandedModule)) {
            float th = row.h + TILE_PAD * 2f;
            if (hit(mx, my, x + SHEET_PAD, ty, w - SHEET_PAD * 2f, th)) {
                applyRow(expandedModule, row.setting, x + SHEET_PAD + 14f, w - SHEET_PAD * 2f - 28f,
                        ty + th / 2f, mx, button);
                return;
            }
            ty += th + TILE_GAP;
        }
    }

    private void switchControl(GuiGraphicsExtractor ctx, float x, float y, float p) {
        p = clamp01(p);
        float r = TOGGLE_H / 2f;
        int top = Theme.mix(TRACK_OFF, Theme.highlight(), p);
        RenderUtils.roundedGradient(ctx, x, y, TOGGLE_W, TOGGLE_H, r, m(top),
                m(solidMode() ? top : Theme.mix(0x21FFFFFF, Theme.isMono() ? 0xFFDCDCDC : Theme.accent(), p)));
        RenderUtils.dot(ctx, x + r + (TOGGLE_W - TOGGLE_H) * p, y + r, r - 2.5f,
                m(Theme.mix(INK, Theme.isMono() ? 0xFF171717 : Theme.onAccent(), p)));
    }

    // ═════════════════════════════════════════════════════════════════
    // Configs view
    // ═════════════════════════════════════════════════════════════════

    private static final float CFG_ROW = 48f;
    private static final float CFG_GAP = 6f;
    private static final float CFG_NOW_H = 58f;
    private static final float CFG_NEW_H = 90f;
    private static final float CFG_LIST = CFG_NOW_H + CFG_GAP + CFG_NEW_H + 32f;
    private static final float CFG_BTN = 28f;

    private boolean isConfigsView() {
        return nav == configsNav() && searchQuery.isEmpty();
    }

    private boolean isCosmeticsView() {
        return nav == cosmeticsNav() && searchQuery.isEmpty();
    }

    private void refreshConfigs() {
        List<ConfigInfo> list = new ArrayList<>();
        for (String name : ConfigManager.list()) list.add(new ConfigInfo(name, ConfigManager.modified(name)));
        configInfos = list;
        configsRefreshed = System.currentTimeMillis();
        configDirty = ConfigManager.isDirty();
        dirtyChecked = configsRefreshed;
    }

    private void toast(String message, boolean error) {
        configMsg = message;
        configMsgError = error;
        configMsgNanos = System.nanoTime();
    }

    private float cfgY0() {
        return LIST_TOP - scrollAnim.get();
    }

    private float cfgRowY(int i) {
        return cfgY0() + CFG_LIST + i * (CFG_ROW + CFG_GAP);
    }

    private float cfgContentHeight() {
        return CFG_LIST + configInfos.size() * (CFG_ROW + CFG_GAP) - CFG_GAP;
    }

    private static String cfgLabel(String name) {
        return ConfigManager.DEFAULT.equals(name) ? "Default" : name;
    }

    /** Runs a cloud result on the game thread. */
    private void cloudDone(com.ghostvisuals.client.config.CloudConfigs.Result r, String shared) {
        Minecraft.getInstance().execute(() -> {
            if (r.error()) {
                toast(r.message(), true);
                return;
            }
            if (shared != null) {
                Minecraft.getInstance().keyboardHandler.setClipboard(r.code());
                cfgSharedName = shared;
                cfgSharedCode = r.code();
                toast(Lang.t("Code ") + r.code() + Lang.t(" copied. Send it to a friend"), false);
                return;
            }
            String name = ConfigManager.importText("Cloud " + r.code(), r.message());
            if (name == null) toast(Lang.t("That code is not a GhostVisuals config"), true);
            else {
                toast(name.equals(ConfigManager.current()) ? Lang.t("Added ") + name + Lang.t(". You are using it now")
                        : Lang.t("Added ") + name + Lang.t(". Press Use to switch to it"), false);
                cfgText[F_CODE] = "";
            }
            refreshConfigs();
        });
    }

    /** A real button: filled when it is the main thing to press, red text when it removes something. */
    void cfgButton(GuiGraphicsExtractor ctx, String key, String label, float x, float y, float w,
                           boolean primary, boolean danger, String hint, float mx, float my, float dt, Runnable action) {
        float[] r = {x, y, w, CFG_BTN};
        boolean over = in(mx, my, r);
        float hv = anim("cfg" + key, over, dt);
        if (over && hint != null) cfgHint = hint;
        if (primary) {
            float a = 0.88f + 0.12f * hv;
            RenderUtils.roundedGradient(ctx, x, y, w, CFG_BTN, CTRL_R, m(Theme.mulAlpha(Theme.highlight(), a)),
                    m(Theme.mulAlpha(Theme.isMono() ? 0xFFDCDCDC : Theme.accent(), a)));
        } else {
            RenderUtils.rounded(ctx, x, y, w, CFG_BTN, CTRL_R, m(Theme.mix(danger && hint == null ? 0x4DF43F5E : 0x14FFFFFF, danger ? 0x80F43F5E : 0x2EFFFFFF, hv)));
        }
        int ink = primary ? (Theme.isMono() ? 0xFF171717 : Theme.onAccent())
                : danger ? Theme.mix(TEXT_2, Theme.mix(Theme.DANGER, INK, 0.45f), hv) : Theme.mix(TEXT_2, INK, hv);
        RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, label, x + w / 2f, y + CFG_BTN / 2f, m(ink), s(12f));
        cfgHits.add(new CfgHit(r, action));
    }

    void cfgInput(GuiGraphicsExtractor ctx, int field, String placeholder, float x, float y, float w) {
        boolean focus = configInputFocused && cfgField == field;
        RenderUtils.rounded(ctx, x, y, w, CFG_BTN, CTRL_R, m(0x40000000));
        RenderUtils.border(ctx, x, y, w, CFG_BTN, CTRL_R, m(focus ? Theme.mulAlpha(INK, 0.55f) : 0x24FFFFFF));
        float cy = y + CFG_BTN / 2f;
        String text = cfgText[field];
        if (text.isEmpty()) RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, placeholder, x + 11f, cy, m(MUTED), s(12.5f));
        else RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, text, x + 11f, cy, m(INK), s(12.5f));
        if (focus && cursorBlink < 0.5f) {
            RenderUtils.vLine(ctx, x + 11f + RenderUtils.stringWidth(Msdf.Face.MEDIUM, text) * s(12.5f) + 1f, cy - 7f, 14f, m(INK));
        }
        cfgHits.add(new CfgHit(new float[]{x, y, w, CFG_BTN}, () -> cfgFocus(field)));
    }

    void cfgFocus(int field) {
        cfgField = field;
        configInputFocused = true;
        searchFocused = false;
        cursorBlink = 0f;
    }

    private void drawConfigs(GuiGraphicsExtractor ctx, float mx, float my, float dt) {
        long nowMs = System.currentTimeMillis();
        if (since(cfgDrawnNanos) > 500f) cfgAsk = ASK_NONE; // the tab was left with a question open
        cfgDrawnNanos = System.nanoTime();
        if (nowMs - configsRefreshed > 2000L) refreshConfigs();
        else if (nowMs - dirtyChecked > 1000L) {
            configDirty = ConfigManager.isDirty();
            dirtyChecked = nowMs;
        }
        cfgHits.clear();
        cfgHint = "";
        if (my < LIST_TOP - 4f || my > LIST_BOTTOM) my = -10000f;

        float x = gridX, w = gridW, y0 = cfgY0();
        String cur = ConfigManager.current();
        drawConfigNow(ctx, cur, x, y0, w, mx, my, dt);

        float half = (w - CFG_GAP) / 2f, ny = y0 + CFG_NOW_H + CFG_GAP;
        moduleShadow(ctx, x, ny, half, CFG_NEW_H);
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, Lang.t("Make a new config"), x + 18f, ny + 18f, m(INK), s(14f));
        RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, Lang.t("Copies the way everything is set right now"), x + 18f, ny + 35f, m(MUTED), s(11.5f));
        cfgInput(ctx, F_NAME, Lang.t("Type a name, for example PvP"), x + 18f, ny + 49f, half - 36f - 84f);
        cfgButton(ctx, "create", Lang.t("Create"), x + half - 18f - 76f, ny + 49f, 76f, !cfgText[F_NAME].isBlank(), false, null, mx, my, dt, this::createConfig);

        float x2 = x + half + CFG_GAP;
        boolean busy = com.ghostvisuals.client.config.CloudConfigs.isBusy();
        moduleShadow(ctx, x2, ny, half, CFG_NEW_H);
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, Lang.t("Got a code from a friend?"), x2 + 18f, ny + 18f, m(INK), s(14f));
        RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, Lang.t("Adds their config to your list, yours stay as they are"), x2 + 18f, ny + 35f, m(MUTED), s(11.5f));
        cfgInput(ctx, F_CODE, Lang.t("Paste the 8-character code"), x2 + 18f, ny + 49f, half - 36f - 84f);
        cfgButton(ctx, "import", busy ? Lang.t("Wait...") : Lang.t("Add"), x2 + half - 18f - 76f, ny + 49f, 76f, cfgText[F_CODE].length() == 8, false, null, mx, my, dt, this::importConfig);

        for (int i = 0; i < configInfos.size(); i++) {
            float ry = cfgRowY(i);
            if (ry + CFG_ROW < LIST_TOP - 8f || ry > LIST_BOTTOM + 8f) continue;
            drawConfigRow(ctx, configInfos.get(i), cur, x, ry, w, mx, my, dt);
        }

        // drawn last: the hint explains the button under the mouse
        float ly = y0 + CFG_LIST - 16f;
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, Lang.t("Your configs"), x + 6f, ly, m(INK), s(14f));
        RenderUtils.textRight(ctx, Msdf.Face.REGULAR, cfgHint.isEmpty() ? Lang.t("Point at a button to see what it does") : cfgHint,
                x + w - 14f, ly, m(cfgHint.isEmpty() ? MUTED : INK), s(12f));
    }

    /** The config in use, whether it is saved, and auto save. */
    private void drawConfigNow(GuiGraphicsExtractor ctx, String cur, float x, float y, float w, float mx, float my, float dt) {
        boolean on = ConfigManager.isAutoSave();
        float mid = y + CFG_NOW_H / 2f;
        moduleShadow(ctx, x, y, w, CFG_NOW_H);
        RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, Lang.t("You are using"), x + 18f, mid - 11f, m(TEXT_2), s(14f));
        float nx = x + 18f + RenderUtils.stringWidth(Msdf.Face.REGULAR, Lang.t("You are using ")) * s(14f) + 2f;
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, cfgLabel(cur), nx, mid - 11f, m(INK), s(16f));
        RenderUtils.dot(ctx, x + 21.5f, mid + 11f, 3f, m(configDirty ? 0xFFF5B544 : Theme.ONLINE_GREEN));
        String state = !configDirty ? Lang.t("Everything is saved")
                : on ? Lang.t("New changes, they save when you close this menu") : Lang.t("You have changes that are not saved");
        RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, state, x + 31f, mid + 11f, m(configDirty ? INK : TEXT_2), s(12f));

        float tx = x + w - 18f - TOGGLE_W;
        float tg = autoAnim.update(on ? 1f : 0f, dt, 20f);
        switchControl(ctx, tx, mid - TOGGLE_H / 2f, tg);
        RenderUtils.textRight(ctx, Msdf.Face.MEDIUM, Lang.t("Auto save"), tx - 14f, mid - 9f, m(INK), s(13f));
        RenderUtils.textRight(ctx, Msdf.Face.REGULAR, on ? Lang.t("Changes save by themselves") : Lang.t("Off, you press Save yourself"), tx - 14f, mid + 9f, m(MUTED), s(11.5f));
        float areaX = tx - 14f - 160f;
        cfgHits.add(new CfgHit(new float[]{areaX, y + 6f, x + w - 10f - areaX, CFG_NOW_H - 12f}, () -> {
            ConfigManager.setAutoSave(!ConfigManager.isAutoSave());
            toast(ConfigManager.isAutoSave() ? Lang.t("Auto save on") : Lang.t("Auto save off, remember to press Save"), false);
        }));
        if (configDirty) {
            cfgButton(ctx, "save", on ? Lang.t("Save now") : Lang.t("Save"), areaX - 18f - 86f, mid - CFG_BTN / 2f, 86f, true, false, null, mx, my, dt, () -> {
                boolean saved = ConfigManager.save();
                toast(saved ? Lang.t("Saved ") + cfgLabel(ConfigManager.current()) : Lang.t("Could not save"), !saved);
                refreshConfigs();
            });
        }
    }

    private void drawConfigRow(GuiGraphicsExtractor ctx, ConfigInfo info, String cur, float x, float y, float w,
                               float mx, float my, float dt) {
        String name = info.name(), label = cfgLabel(name);
        boolean isCur = name.equals(cur), isDefault = ConfigManager.DEFAULT.equals(name);
        int ask = name.equals(cfgAskName) ? cfgAsk : ASK_NONE;
        float mid = y + CFG_ROW / 2f, by = mid - CFG_BTN / 2f, right = x + w - 14f, tx = x + 48f;
        moduleShadow(ctx, x, y, w, CFG_ROW);
        if (isCur) {
            RenderUtils.border(ctx, x + 3f, y + 3f, w - 6f, CFG_ROW - 6f, Math.min(14f, CFG_ROW * 0.3f), m(Theme.mulAlpha(Theme.highlight(), 0.55f)));
            RenderUtils.dot(ctx, x + 27f, mid, 9f, m(Theme.highlight()));
            RenderUtils.lucide(ctx, Msdf.CHECK, x + 27f, mid, 11f, m(Theme.isMono() ? 0xFF171717 : Theme.onAccent()));
        } else {
            RenderUtils.border(ctx, x + 18f, mid - 9f, 18f, 18f, 9f, m(0x38FFFFFF));
        }

        if (ask == ASK_RENAME) {
            cfgInput(ctx, F_RENAME, Lang.t("New name"), tx - 6f, by, 300f);
            cfgButton(ctx, "no" + name, Lang.t("Cancel"), right - 74f, by, 74f, false, false, null, mx, my, dt, this::cfgCancel);
            cfgButton(ctx, "yes" + name, Lang.t("Save name"), right - 74f - 8f - 92f, by, 92f, true, false, null, mx, my, dt, this::renameConfig);
            return;
        }
        String title = label, desc;
        if (ask == ASK_DELETE) {
            title = Lang.t("Delete ") + label + "?";
            desc = isCur ? Lang.t("It is gone for good, and you go back to Default") : Lang.t("It is gone for good");
            cfgButton(ctx, "no" + name, Lang.t("Keep it"), right - 74f, by, 74f, false, false, null, mx, my, dt, this::cfgCancel);
            cfgButton(ctx, "yes" + name, Lang.t("Delete"), right - 74f - 8f - 74f, by, 74f, false, true, null, mx, my, dt, () -> {
                cfgAsk = ASK_NONE;
                boolean ok = ConfigManager.delete(name);
                toast(ok ? Lang.t("Deleted ") + label : Lang.t("Could not delete ") + label, !ok);
                refreshConfigs();
            });
        } else if (ask == ASK_SWITCH) {
            title = Lang.t("Switch to ") + label + "?";
            desc = cfgLabel(cur) + Lang.t(" has changes that are not saved");
            cfgButton(ctx, "no" + name, Lang.t("Cancel"), right - 74f, by, 74f, false, false, null, mx, my, dt, this::cfgCancel);
            cfgButton(ctx, "drop" + name, Lang.t("Switch without saving"), right - 74f - 8f - 154f, by, 154f, false, true, null, mx, my, dt, () -> useConfig(name));
            cfgButton(ctx, "yes" + name, Lang.t("Save and switch"), right - 74f - 8f - 154f - 8f - 122f, by, 122f, true, false, null, mx, my, dt, () -> {
                if (ConfigManager.save()) useConfig(name);
                else toast(Lang.t("Could not save ") + cfgLabel(ConfigManager.current()), true);
            });
        } else {
            boolean busy = com.ghostvisuals.client.config.CloudConfigs.isBusy();
            // the columns line up, also when Default has fewer buttons
            float del = right - 66f, ren = del - 6f - 70f, share = ren - 6f - 88f, use = share - 6f - 66f;
            if (name.equals(cfgSharedName)) desc = Lang.t("Code ") + cfgSharedCode + Lang.t(", copied. Send it to a friend");
            else if (isDefault) desc = Lang.t("Always here, you cannot delete it");
            else desc = Lang.t("Saved ") + Instant.ofEpochMilli(info.modified()).atZone(ZoneId.systemDefault()).format(Lang.polish() ? PL_CONFIG_DATE : CFG_DATE);
            if (isCur) RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, Lang.t("In use"), use + 33f, mid, m(INK), s(12f));
            else cfgButton(ctx, "use" + name, Lang.t("Use"), use, by, 66f, true, false, Lang.t("Use: changes everything to how it is saved in ") + label, mx, my, dt, () -> {
                if (!ConfigManager.isAutoSave() && ConfigManager.isDirty()) cfgOpen(name, ASK_SWITCH);
                else useConfig(name);
            });
            cfgButton(ctx, "share" + name, busy ? Lang.t("Wait...") : Lang.t("Share code"), share, by, 88f, false, false,
                    Lang.t("Share code: copies a short code, a friend pastes it on this tab"), mx, my, dt, () -> {
                if (name.equals(ConfigManager.current()) && ConfigManager.isDirty()) ConfigManager.save();
                toast(Lang.t("Making a code..."), false);
                com.ghostvisuals.client.config.CloudConfigs.share(name, r -> cloudDone(r, name));
            });
            if (!isDefault) {
                cfgButton(ctx, "ren" + name, Lang.t("Rename"), ren, by, 70f, false, false, Lang.t("Rename: only the name changes"), mx, my, dt, () -> {
                    cfgOpen(name, ASK_RENAME);
                    cfgText[F_RENAME] = name;
                    cfgFocus(F_RENAME);
                });
                cfgButton(ctx, "del" + name, Lang.t("Delete"), del, by, 66f, false, true, Lang.t("Delete: asks you once more first"), mx, my, dt, () -> cfgOpen(name, ASK_DELETE));
            }
        }
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, title, tx, mid - 9f, m(INK), s(14f));
        RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, desc, tx, mid + 9f, m(MUTED), s(11.5f));
    }

    private static final DateTimeFormatter PL_DATE = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.forLanguageTag("pl"));
    private static final DateTimeFormatter PL_CONFIG_DATE = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.forLanguageTag("pl"));
    private static final DateTimeFormatter CFG_DATE = DateTimeFormatter.ofPattern("MMM d, HH:mm", java.util.Locale.ENGLISH);

    private void cfgOpen(String name, int ask) {
        cfgAskName = name;
        cfgAsk = ask;
    }

    private void cfgCancel() {
        cfgAsk = ASK_NONE;
        configInputFocused = false;
    }

    private void useConfig(String name) {
        cfgAsk = ASK_NONE;
        boolean ok = ConfigManager.load(name);
        toast(ok ? Lang.f("You are using %s now", cfgLabel(name)) : Lang.t("Could not open ") + cfgLabel(name), !ok);
        refreshConfigs();
    }

    private void drawToast(GuiGraphicsExtractor ctx) {
        float age = since(configMsgNanos);
        if (configMsg.isEmpty() || age > 3000f) return;
        float a = clamp01(Math.min(age / 120f, (3000f - age) / 300f));
        float tw = RenderUtils.stringWidth(Msdf.Face.MEDIUM, configMsg) * s(12f) + 32f;
        // beside the title, where it never covers a button
        float tx = gridX + gridW - tw - 4f;
        float ty = 107f;
        float saved = al;
        al = a;
        com.ghostvisuals.client.hud.HudStyle.surface(ctx, tx, ty, tw, 28f, CTRL_R + 2f, 0xFF242424, al);
        RenderUtils.dot(ctx, tx + 13f, ty + 14f, 2.5f, m(configMsgError ? Theme.DANGER : INK));
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, configMsg, tx + 22f, ty + 14f, m(INK), s(12f));
        al = saved;
    }

    private boolean configClick(float mx, float my, int button) {
        if (button != 0) return true;
        configInputFocused = false;
        for (CfgHit h : cfgHits) {
            if (!in(mx, my, h.r())) continue;
            h.action().run();
            break;
        }
        return true;
    }

    private void createConfig() {
        String name = nameError(cfgText[F_NAME], F_NAME) ? null : ConfigManager.create(cfgText[F_NAME]);
        if (name == null) return;
        toast(Lang.t("Created ") + name + Lang.t(". You are using it now"), false);
        cfgText[F_NAME] = "";
        configInputFocused = false;
        refreshConfigs();
    }

    private void renameConfig() {
        String old = cfgAskName;
        String wanted = cfgText[F_RENAME];
        if (!ConfigManager.sanitize(wanted).equalsIgnoreCase(old) && nameError(wanted, F_RENAME)) return;
        String name = ConfigManager.rename(old, wanted);
        toast(name == null ? Lang.t("Could not rename ") + old : Lang.t("Renamed to ") + name, name == null);
        if (name != null && old.equals(cfgSharedName)) cfgSharedName = name;
        cfgCancel();
        refreshConfigs();
    }

    /** Says what is wrong with a name and puts the cursor back in its field. */
    private boolean nameError(String raw, int field) {
        String name = ConfigManager.sanitize(raw);
        String error = raw.isBlank() ? Lang.t("Type a name first")
                : name.isEmpty() ? Lang.t("That name will not work, try another one")
                : ConfigManager.exists(name) ? Lang.t("You already have a config called ") + name : null;
        if (error == null) return false;
        toast(error, true);
        cfgFocus(field);
        return true;
    }

    private void importConfig() {
        if (cfgText[F_CODE].length() != 8) {
            toast(Lang.t("A code has 8 letters and numbers"), true);
            cfgFocus(F_CODE);
            return;
        }
        toast(Lang.t("Getting the config..."), false);
        com.ghostvisuals.client.config.CloudConfigs.load(cfgText[F_CODE], "Cloud", r -> cloudDone(r, null));
    }

    /** Adds typed or pasted text to the focused field, keeping only what a name or a code can hold. */
    private void cfgType(String text) {
        String all = cfgText[cfgField] + text;
        if (cfgField == F_CODE) cfgText[F_CODE] = com.ghostvisuals.client.config.CloudConfigs.cleanCode(all);
        else if (cfgField == F_SKIN || cfgField == F_CAPE) {
            all = all.replaceAll("[^A-Za-z0-9_]", "");
            cfgText[cfgField] = all.length() > 16 ? all.substring(0, 16) : all;
        }
        else {
            all = all.replaceAll("[^A-Za-z0-9 _\\-]", "");
            cfgText[cfgField] = all.length() > 24 ? all.substring(0, 24) : all;
        }
    }

    // ═════════════════════════════════════════════════════════════════
    // Three-dots menu
    // ═════════════════════════════════════════════════════════════════

    private static final String[] MENU_ITEMS = {"Appearance", "HUD layout", "Safe mode", "GUI key", "HUD editor key"};
    private static final String[] MENU_HINTS = {"Colors, glass and size", "Move and resize widgets", "", "Click to change", "Click to change"};
    private static final int[] MENU_GLYPHS = {Msdf.PALETTE, Msdf.PANEL, Msdf.CHECK, Msdf.KEYBOARD, Msdf.KEYBOARD};
    private static final float MENU_W = 238f;
    private static final float MENU_ITEM_H = 48f;
    private static final float MENU_PAD = 6f;

    private long ctxNanos;
    private long safeWarnNanos;

    private String menuItem(int i) {
        if (i == 3) return bindingGui ? Lang.t("Press a key...") : Lang.t("GUI key: ") + com.ghostvisuals.client.GhostClient.guiKeyLabel();
        if (i == 4) return bindingHud ? Lang.t("Press a key...") : Lang.t("HUD editor key: ") + com.ghostvisuals.client.GhostClient.hudKeyLabel();
        if (i == 2) return com.ghostvisuals.client.module.SafeMode.isOn() ? Lang.t("Safe mode: ON") : Lang.t("Safe mode: OFF");
        return Lang.t(MENU_ITEMS[i]);
    }

    private String menuHint(int i) {
        if (i == 3 && bindingGui) return Lang.t("Esc to cancel");
        if (i == 4 && bindingHud) return Lang.t("Esc to cancel");
        if (i != 2) return Lang.t(MENU_HINTS[i]);
        if (safeConfirm()) return Lang.t("Warning! Click again to turn OFF");
        return com.ghostvisuals.client.module.SafeMode.hint();
    }

    private boolean safeConfirm() {
        return safeWarnNanos != 0L && since(safeWarnNanos) < 6000f;
    }

    private float menuH() {
        return MENU_PAD * 2f + MENU_ITEMS.length * MENU_ITEM_H;
    }

    private float menuX() {
        return WIN_W - MENU_W - 18f;
    }

    private float menuY() {
        return 64f;
    }

    private void drawContextMenu(GuiGraphicsExtractor ctx, float mx, float my, float dt) {
        float fade = ctxA.update(ctxOpen ? 1f : 0f, dt, 22f);
        if (fade < 0.03f) return;

        boolean motion = Theme.guiAnimations();
        float t = motion ? since(ctxNanos) / 1000f : 10f;
        // grows out of the three dots with a small overshoot, shrinks back into them
        float grow = ctxOpen ? (motion ? springF(t, 2.8f, 0.62f) : 1f) : fade;
        float scale = 0.35f + 0.65f * grow;
        float x = menuX(), y = menuY(), w = MENU_W, h = menuH();
        Matrix3x2fStack pose = ctx.pose();
        pose.pushMatrix();
        pose.translate(x + w - 12f, y);
        pose.scale(scale, scale);
        pose.translate(-(x + w - 12f), -y);

        al = Math.min(1f, fade);
        RenderUtils.shadow(ctx, x, y, w, h, 18f, 28, 0, al * 0.55f);
        com.ghostvisuals.client.hud.HudStyle.surface(ctx, x, y, w, h, 18f, 0xF5151518, al);

        float base = al;
        for (int i = 0; i < MENU_ITEMS.length; i++) {
            float in = motion ? easeOutN(clamp01((t - 0.05f - i * 0.06f) / 0.26f), 3f) : 1f;
            al = base * in;
            float iy = y + MENU_PAD + i * MENU_ITEM_H;
            float ix = x + 18f * (1f - in);
            float hv = anim("menu" + i, hit(mx, my, x + MENU_PAD, iy, w - MENU_PAD * 2f, MENU_ITEM_H), dt);
            if (hv > 0.02f) {
                RenderUtils.rounded(ctx, x + MENU_PAD, iy + 1f, w - MENU_PAD * 2f, MENU_ITEM_H - 2f, 13f,
                        m(Theme.mulAlpha(0x17FFFFFF, hv)));
            }
            float gx = ix + MENU_PAD + 22f, gy = iy + MENU_ITEM_H / 2f;
            RenderUtils.dot(ctx, gx, gy, 15f, m(Theme.mix(0x14FFFFFF, Theme.highlight(), hv)));
            RenderUtils.lucide(ctx, MENU_GLYPHS[i], gx, gy, 14f + hv,
                    m(Theme.mix(INK, Theme.isMono() ? 0xFF101012 : Theme.onAccent(), hv)));
            float tx = ix + MENU_PAD + 46f + 2f * hv;
            RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, menuItem(i), tx, gy - 7f, m(INK), s(12.5f));
            RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, menuHint(i), tx, gy + 9f, m(MUTED), s(10f));
        }
        pose.popMatrix();
        al = 1f;
    }

    private boolean contextClick(float mx, float my, int button) {
        bindingGui = bindingHud = false;
        float x = menuX(), y = menuY();
        for (int i = 0; i < MENU_ITEMS.length; i++) {
            float iy = y + MENU_PAD + i * MENU_ITEM_H;
            if (button == 0 && hit(mx, my, x + MENU_PAD, iy, MENU_W - MENU_PAD * 2f, MENU_ITEM_H)) {
                if (i == 3 || i == 4) {
                    if (i == 3) bindingGui = true;
                    else bindingHud = true;
                    searchFocused = configInputFocused = false;
                    bindingModule = null;
                    bindingKey = null;
                    return true;
                }
                if (i == 2) {
                    if (!com.ghostvisuals.client.module.SafeMode.isOn()) {
                        com.ghostvisuals.client.module.SafeMode.turnOn();
                        safeWarnNanos = 0L;
                    } else if (!com.ghostvisuals.client.module.SafeMode.wasEverOff() && !safeConfirm()) {
                        safeWarnNanos = System.nanoTime(); // first time: show a warning, keep the menu open
                        return true;
                    } else {
                        com.ghostvisuals.client.module.SafeMode.turnOff();
                        safeWarnNanos = 0L;
                    }
                    return true;
                }
                ctxOpen = false;
                if (i == 0) popup.toggle();
                else if (i == 1 && com.ghostvisuals.client.hud.HudManager.get() != null) {
                    Minecraft.getInstance().gui.setScreen(new HudEditorScreen(this));
                }
                return true;
            }
        }
        ctxOpen = false;
        return true;
    }

    // ═════════════════════════════════════════════════════════════════
    // Account: a tile with your head next to the category bar, and its panel
    // ═════════════════════════════════════════════════════════════════

    private static final float ACC_W = 304f, ACC_HEAD = 78f, ACC_ROW = 54f, ACC_PAD = 8f;
    private static final float ACC_H = ACC_HEAD + 3 * ACC_ROW + ACC_PAD;
    private static final String[] ACC_ROWS = {"GhostVisuals online", "Discord RPC", "Emote key"};
    private static final int[] ACC_GLYPHS = {Msdf.GLOBE, Msdf.STAR, Msdf.SPARKLES};

    private boolean accountOpen;
    private long accountNanos;
    private final Animation accountA = new Animation(0f);

    private static String nick() {
        var user = Minecraft.getInstance().getUser();
        return user != null ? user.getName() : Lang.t("Player");
    }

    /** x, y, width, height: on the line of the bar, at the left edge of the window (at the bottom of an upright bar). */
    private float[] accountRect() {
        float across = dockAcross() - DOCK_H / 2f;
        if (dockUpright()) {
            float h = Math.min(DOCK_H, WIN_H - dockStart() - dockLength() - 8f);
            return new float[]{across, WIN_H - h, DOCK_H, h};
        }
        float text = Math.max(RenderUtils.stringWidth(Msdf.Face.MEDIUM, nick()) * s(14f),
                RenderUtils.stringWidth(Msdf.Face.REGULAR, accountState()) * s(10.5f) + 11f);
        return new float[]{0f, across, Math.min(dockStart() - 14f, 62f + text + 24f), DOCK_H};
    }

    private static String accountState() {
        return com.ghostvisuals.client.online.GhostOnline.isOn() ? Lang.t("Online") : Lang.t("Offline");
    }

    private static int stateColor() {
        return com.ghostvisuals.client.online.GhostOnline.isOn() ? 0xFF4ADE80 : 0xFF85858C;
    }

    private boolean overAccount(float mx, float my) {
        float[] r = accountRect();
        return hit(mx, my, r[0], r[1], r[2], r[3]);
    }

    private void head(GuiGraphicsExtractor ctx, float cx, float cy, float size) {
        var player = Minecraft.getInstance().player;
        if (player == null) {
            RenderUtils.lucide(ctx, Msdf.EYE, cx, cy, size * 0.6f, m(INK));
            return;
        }
        Matrix3x2fStack pose = ctx.pose();
        pose.pushMatrix();
        pose.translate(cx - size / 2f, cy - size / 2f);
        pose.scale(size / 32f, size / 32f);
        net.minecraft.client.gui.components.PlayerFaceExtractor.extractRenderState(ctx, player.getSkin(), 0, 0, 32, Theme.mulAlpha(0xFFFFFFFF, al));
        pose.popMatrix();
    }

    private void drawAccount(GuiGraphicsExtractor ctx, float mx, float my, float dt) {
        float show = enter(0.24f, 0.32f) * dockSwap.get();
        if (show < 0.01f) return;
        float before = al;
        al *= show;
        float[] r = accountRect();
        boolean upright = dockUpright();
        float outward = (dockSide == Theme.BAR_TOP || dockSide == Theme.BAR_LEFT ? -14f : 14f) * (1f - show);
        float x = r[0] + (upright ? outward : 0f), y = r[1] + (upright ? 0f : outward), w = r[2], h = r[3];
        float round = Math.min(Theme.round(32f), h / 2f);
        boolean free = !paletteOpen && !popup.isOpen() && !ctxOpen && !accountOpen && expandedModule == null;
        float hv = anim("account", accountOpen || free && overAccount(mx, my), dt);
        RenderUtils.shadow(ctx, x, y, w, h, round, 18, 0, al * 0.46f);
        if (glassOn()) Glass.menu(ctx, x, y, w, h, round, Glass.tint(Glass.TINT), al, Glass.BLUR, 9f);
        else if (Theme.isBlur()) Glass.frost(ctx, x, y, w, h, round, al, .58f);
        else Glass.solid(ctx, x, y, w, h, round, al);
        if (hv > 0.02f) RenderUtils.rounded(ctx, x + 3f, y + 3f, w - 6f, h - 6f, Math.max(0f, round - 3f), m(Theme.mulAlpha(0x12FFFFFF, hv)));
        boolean small = upright || w < 112f;
        float size = small ? Math.min(32f, h - 18f) : 32f, cx = small ? x + w / 2f : x + 34f, cy = y + h / 2f;
        head(ctx, cx, cy, size + 2f * hv);
        if (small) {
            RenderUtils.dot(ctx, cx + size / 2f, cy + size / 2f, 5.5f, m(0xFF161618));
            RenderUtils.dot(ctx, cx + size / 2f, cy + size / 2f, 3.5f, m(stateColor()));
        } else {
            float tx = x + 62f, room = w - 62f - 20f;
            RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, RenderUtils.clip(font, nick(), room, s(14f)), tx, cy - 8f, m(INK), s(14f));
            RenderUtils.dot(ctx, tx + 3f, cy + 10f, 3f, m(stateColor()));
            RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, accountState(), tx + 11f, cy + 10f, m(Theme.mix(TEXT_2, INK, hv)), s(10.5f));
        }
        al = before;
    }

    /** x and y of the open panel: beside the tile, towards the middle of the window. */
    private float[] accountPanel() {
        float[] r = accountRect();
        return switch (dockSide) {
            case Theme.BAR_TOP -> new float[]{r[0], r[1] + r[3] + 10f};
            case Theme.BAR_LEFT -> new float[]{r[0] + r[2] + 10f, r[1] + r[3] - ACC_H};
            case Theme.BAR_RIGHT -> new float[]{r[0] - 10f - ACC_W, r[1] + r[3] - ACC_H};
            default -> new float[]{r[0], r[1] - 10f - ACC_H};
        };
    }

    private void drawAccountPanel(GuiGraphicsExtractor ctx, float mx, float my, float dt) {
        float fade = accountA.update(accountOpen ? 1f : 0f, dt, 22f);
        if (fade < 0.03f) return;
        boolean motion = Theme.guiAnimations();
        float t = motion ? since(accountNanos) / 1000f : 10f;
        float grow = accountOpen ? (motion ? springF(t, 2.8f, 0.66f) : 1f) : fade;
        float scale = 0.4f + 0.6f * grow;
        float[] at = accountPanel(), tile = accountRect();
        float x = at[0], y = at[1], w = ACC_W, h = ACC_H;
        // grows out of the head on the tile
        float ox = Math.max(x, Math.min(x + w, tile[0] + 34f)), oy = tile[1] > y + h ? y + h : tile[1] < y ? y : tile[1] + tile[3] / 2f;
        Matrix3x2fStack pose = ctx.pose();
        pose.pushMatrix();
        pose.translate(ox, oy);
        pose.scale(scale, scale);
        pose.translate(-ox, -oy);
        al = Math.min(1f, fade);
        float round = Math.min(Theme.round(24f), 24f);
        RenderUtils.shadow(ctx, x, y, w, h, round, 28, 0, al * 0.55f);
        com.ghostvisuals.client.hud.HudStyle.surface(ctx, x, y, w, h, round, 0xF5151518, al);

        float cy = y + ACC_HEAD / 2f + 2f;
        head(ctx, x + 40f, cy, 42f);
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, RenderUtils.clip(font, nick(), w - 92f, s(17f)), x + 74f, cy - 9f, m(INK), s(17f));
        RenderUtils.dot(ctx, x + 77f, cy + 12f, 3f, m(stateColor()));
        RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, accountState(), x + 85f, cy + 12f, m(TEXT_2), s(11.5f));
        RenderUtils.hLine(ctx, x + 18f, y + ACC_HEAD - 1f, w - 36f, m(LINE_HI));

        boolean[] on = {com.ghostvisuals.client.online.GhostOnline.isOn(), Theme.discordStatus()};
        float base = al;
        for (int i = 0; i < ACC_ROWS.length; i++) {
            float in = motion ? easeOutN(clamp01((t - 0.06f - i * 0.06f) / 0.26f), 3f) : 1f;
            al = base * in;
            float iy = y + ACC_HEAD + 2f + i * ACC_ROW, mid = iy + ACC_ROW / 2f, ix = x - 16f * (1f - in);
            float hv = anim("acc" + i, accountOpen && hit(mx, my, x + ACC_PAD, iy, w - ACC_PAD * 2f, ACC_ROW), dt);
            if (hv > 0.02f) RenderUtils.rounded(ctx, x + ACC_PAD, iy + 1f, w - ACC_PAD * 2f, ACC_ROW - 2f, 15f, m(Theme.mulAlpha(0x17FFFFFF, hv)));
            RenderUtils.dot(ctx, ix + 34f, mid, 15f, m(0x14FFFFFF));
            RenderUtils.lucide(ctx, ACC_GLYPHS[i], ix + 34f, mid, 14f + hv, m(INK));
            float room;
            if (i < 2) {
                float p = anim("accOn" + i, on[i], dt);
                switchControl(ctx, x + w - 20f - TOGGLE_W, mid - TOGGLE_H / 2f, p);
                room = w - 58f - TOGGLE_W - 28f;
                if (i == 1) {
                    float ew = accountEditW(), ex = x + w - 20f - TOGGLE_W - 10f - ew;
                    float eh = anim("accEdit", accountOpen && hit(mx, my, ex, mid - 13f, ew, 26f), dt);
                    RenderUtils.rounded(ctx, ex, mid - 13f, ew, 26f, 8f, m(Theme.mix(0x1FFFFFFF, 0x40FFFFFF, eh)));
                    RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, Lang.t("Edit"), ex + ew / 2f, mid, m(INK), s(12f));
                    room -= ew + 10f;
                }
            } else {
                String key = bindingEmote ? "..." : com.ghostvisuals.client.GhostClient.emoteKeyLabel();
                key = RenderUtils.clip(font, key, 92f, s(12f));
                float kw = Math.max(30f, RenderUtils.stringWidth(Msdf.Face.MEDIUM, key) * s(12f) + 20f), kx = x + w - 20f - kw;
                RenderUtils.rounded(ctx, kx, mid - 13f, kw, 26f, 8f, m(bindingEmote ? Theme.highlight() : Theme.mix(0x1FFFFFFF, 0x33FFFFFF, hv)));
                RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, key, kx + kw / 2f, mid,
                        m(bindingEmote ? (Theme.isMono() ? 0xFF101012 : Theme.onAccent()) : INK), s(12f));
                room = w - 58f - kw - 28f;
            }
            String hint = switch (i) {
                case 0 -> com.ghostvisuals.client.online.GhostOnline.hint();
                case 1 -> on[1] ? Lang.t("Shown on Discord") : Lang.t("Hidden on Discord");
                default -> bindingEmote ? Lang.t("Press a key, Esc to unbind")
                        : com.ghostvisuals.client.GhostClient.emoteKeySet() ? Lang.t("Opens the emote wheel") : Lang.t("No key, click to set one");
            };
            RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, Lang.t(ACC_ROWS[i]), ix + 58f, mid - 7f, m(INK), s(13f));
            RenderUtils.textCentered(ctx, Msdf.Face.REGULAR, RenderUtils.clip(font, hint, room, s(10f)), ix + 58f, mid + 9f, m(MUTED), s(10f));
        }
        pose.popMatrix();
        al = 1f;
    }

    private static float accountEditW() {
        return RenderUtils.stringWidth(Msdf.Face.MEDIUM, Lang.t("Edit")) * s(12f) + 20f;
    }

    private boolean accountClick(float mx, float my, int button) {
        boolean waiting = bindingEmote;
        bindingEmote = false;
        float[] at = accountPanel();
        if (!hit(mx, my, at[0], at[1], ACC_W, ACC_H)) {
            accountOpen = false;
            return true;
        }
        int row = (int) Math.floor((my - at[1] - ACC_HEAD - 2f) / ACC_ROW);
        if (button != 0 || my < at[1] + ACC_HEAD + 2f || row >= ACC_ROWS.length) return true;
        if (row == 0) com.ghostvisuals.client.online.GhostOnline.set(!com.ghostvisuals.client.online.GhostOnline.isOn());
        else if (row == 1 && hit(mx, my, at[0] + ACC_W - 30f - TOGGLE_W - accountEditW(),
                at[1] + ACC_HEAD + 2f + 1.5f * ACC_ROW - 13f, accountEditW(), 26f)) {
            Minecraft.getInstance().gui.setScreen(new DiscordScreen(this));
        } else if (row == 1) Theme.setDiscordStatus(!Theme.discordStatus());
        else bindingEmote = !waiting;
        return true;
    }

    // ═════════════════════════════════════════════════════════════════
    // Glyphs
    // ═════════════════════════════════════════════════════════════════

    private static int glyph(Category cat) {
        if (cat == null) return Msdf.GLOBE;
        return switch (cat) {
            case VISUALS -> Msdf.EYE;
            case MOVEMENT -> Msdf.MOVE;
            case PLAYER -> Msdf.SWORDS;


            default -> Msdf.MORE;
        };
    }

    private void searchGlyph(GuiGraphicsExtractor ctx, float cx, float cy, float k, int color) {
        Matrix3x2fStack pose = ctx.pose();
        pose.pushMatrix();
        pose.translate(cx, cy);
        pose.scale(k, k);
        RenderUtils.drawSearchIcon(ctx, 0f, 0f, color);
        pose.popMatrix();
    }

    private void clearGlyph(GuiGraphicsExtractor ctx, float cx, float cy, int color) {
        Matrix3x2fStack pose = ctx.pose();
        pose.pushMatrix();
        pose.translate(cx, cy);
        pose.scale(1.1f, 1.1f);
        RenderUtils.drawClearIcon(ctx, 0f, 0f, color);
        pose.popMatrix();
    }

    // ═════════════════════════════════════════════════════════════════
    // Layout
    // ═════════════════════════════════════════════════════════════════

    private void layout(float scroll, float dt) {
        cards.clear();

        if (isHomeView()) {
            maxScroll = 0f;
            return;
        }

        if (isConfigsView()) {
            maxScroll = Math.max(0f, cfgContentHeight() - (LIST_BOTTOM - LIST_TOP) + 2f);
            return;
        }

        if (isCosmeticsView()) {
            maxScroll = Math.max(0f, cosmetics.height() - (LIST_BOTTOM - LIST_TOP) + 2f);
            return;
        }

        List<Module> modules = getFilteredModules();
        int columns = Theme.columns();
        float cardW = (gridW - GAP * (columns - 1)) / columns;
        int rows = (modules.size() + columns - 1) / columns;
        float viewport = LIST_BOTTOM - LIST_TOP;
        maxScroll = Math.max(0f, rows * ROW_STEP - viewport);
        scroll = clamp(scroll, 0f, maxScroll);
        for (int i = 0; i < modules.size(); i++) {
            int col = i % columns;
            cards.add(new CardLayout(modules.get(i), gridX + col * (cardW + GAP),
                    LIST_TOP - scroll + i / columns * ROW_STEP, cardW, CARD_H));
        }
    }

    private List<Module> getFilteredModules() {
        List<Module> result = new ArrayList<>();
        String q = searchQuery.trim().toLowerCase(Locale.ROOT);

        for (Module mod : ModuleManager.getInstance().getModules()) {
            if (!q.isEmpty()) {
                if (!matchesText(mod.getName(), q)
                        && !displayName(mod).toLowerCase(Locale.ROOT).contains(q)
                        && !shortDescription(mod).toLowerCase(Locale.ROOT).contains(q)
                        && !matchesText(mod.getDescription(), q)
                        && !matchesText(mod.getCategory().getDisplayName(), q)
                        && matchingSetting(mod, q) == null) {
                    continue;
                }
            } else if (!mod.isListed() || nav >= cosmeticsNav()) {
                continue;
            } else if (nav == 0) {
                continue;
            } else if (nav >= 2 && mod.getCategory() != navCategory(nav)) {
                continue;
            }
            if (filter == 1 && !mod.isEnabled()) continue;
            if (filter == 2 && mod.isEnabled()) continue;
            result.add(mod);
        }
        return result;
    }

    private static List<RowHit> buildRows(Module module) {
        List<RowHit> rows = new ArrayList<>();
        float y = rowHeight(BindSetting.INSTANCE);
        rows.add(new RowHit(BindSetting.INSTANCE, 0f, y));
        for (Setting setting : module.getSettings()) {
            if (!setting.isShown()) continue;
            float h = rowHeight(setting);
            rows.add(new RowHit(setting, y, h));
            y += h;
        }
        return rows;
    }

    private static String keyLabel(int key) {
        if (key <= 0) return Lang.t("None");
        return InputConstants.Type.KEYSYM.getOrCreate(key).getDisplayName().getString();
    }

    private static float rowHeight(Setting setting) {
        return setting instanceof ColorSetting ? 40f : setting instanceof NumberSetting ? 38f : 29f;
    }

    // ═════════════════════════════════════════════════════════════════
    // Input
    // ═════════════════════════════════════════════════════════════════

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean consumed) {
        if (busy()) return true;

        float scale = uiScale();
        float mx = (float) ((event.x() - originX(scale)) / scale);
        float my = (float) ((event.y() - originY(scale)) / scale);
        int button = event.button();
        clickY = my;
        endHex();

        if (paletteOpen) return paletteClick(mx, my);

        if (dropdown != null) {
            float[] r = dropdownRect();
            if (hit(mx, my, r[0], r[1], r[2], r[3])) {
                int i = (int) ((my - r[1] - 4f) / 24f);
                if (i >= 0 && i < dropdown.count()) dropdown.setIndex(dropdown.inRow(i));
            }
            dropdown = null;
            return true;
        }

        if (ctxOpen) return contextClick(mx, my, button);
        if (accountOpen) return accountClick(mx, my, button);

        if (popup.isOpen() && popup.mouseClicked(mx, my)) return true;
        if (popup.isOpen()) {
            popup.close();
            return true;
        }

        if (expandedModule != null) {
            sheetClick(mx, my, button);
            return true;
        }

        if (button == 0 && overAccount(mx, my)) {
            accountOpen = true;
            accountNanos = System.nanoTime();
            inspect(null);
            searchFocused = configInputFocused = false;
            bindingModule = null;
            bindingKey = null;
            return true;
        }
        int dest = dockHit(mx, my);
        if (dest >= 0) {
            inspect(null);
            searchFocused = configInputFocused = false;
            goTo(dest);
            return true;
        }
        if (hit(mx, my, WIN_W - PAD - 36f, 22f, 36f, 36f)) {
            ctxOpen = true;
            ctxNanos = System.nanoTime();
            return true;
        }


        if (hit(mx, my, searchX(), searchY(), SEARCH_W, SEARCH_H)) {
            if (!searchQuery.isEmpty() && mx >= searchX() + SEARCH_W - 28f) {
                searchQuery = "";
                scrollTarget = 0f;
                resetContent();
            } else {
                searchFocused = true;
                configInputFocused = false;
            }
            return true;
        }
        searchFocused = false;

        if (button == 0 && isCosmeticsView() && cosmetics.tabClick(mx, my)) return true;

        if (button == 0 && !isConfigsView() && !isCosmeticsView() && !isHomeView() && hit(mx, my, chipsX(), 97f, CHIPS_W, SEARCH_H)) {
            int idx = (int) ((mx - chipsX() - 2f) / ((CHIPS_W - 4f) / FILTERS.length));
            filter = Math.max(0, Math.min(FILTERS.length - 1, idx));
            scrollTarget = 0f;
            resetContent();
            return true;
        }

        if (button == 0 && hit(mx, my, 0f, 0f, WIN_W, TOP_H)) {
            draggingWindow = true;
            grabX = event.x();
            grabY = event.y();
            return true;
        }

        if (isHomeView() && mx >= gridX - 4f && mx <= gridX + gridW + 4f && my >= LIST_TOP - 4f && my <= LIST_BOTTOM) {
            return homeClick(mx, my, button);
        }

        if ((isConfigsView() || isCosmeticsView()) && mx >= gridX - 4f && mx <= gridX + gridW + 4f && my >= LIST_TOP - 4f && my <= LIST_BOTTOM) {
            return configClick(mx, my, button);
        }

        if (mx >= gridX - 4f && mx <= gridX + gridW + 4f && my >= LIST_TOP - 4f && my <= LIST_BOTTOM) {
            for (CardLayout card : cards) {
                if (!card.contains(mx, my)) continue;
                Module module = card.module;
                float toggleX = card.x + card.w - 14f - TOGGLE_W;
                if (button == 0 && mx >= toggleX - 6f && Math.abs(my - card.y - CARD_H / 2f + 10f) <= 16f) {
                    module.toggle();
                    return true;
                }

                if (module.isListed()) inspect(module);
                else openCosmetics(CosmeticsPage.tabOf(module));
                return true;
            }
            return true;
        }

        return mx >= 0f && mx <= WIN_W && my >= 0f && my <= WIN_H;
    }

    private void applyRow(Module module, Setting setting, float rowX, float rowW, float rowCenterY, float mx, int button) {
        if (setting instanceof BindSetting) {
            float segW = 116f, keyW = 60f;
            float segX = rowX + rowW - segW;
            float keyX = segX - 8f - keyW;
            if (mx >= keyX && mx <= keyX + keyW) {
                bindingModule = bindingModule == module ? null : module;
                bindingKey = null;
            } else if (mx >= segX && mx <= segX + segW) {
                module.setBindMode(mx < segX + segW / 2f ? Module.BindMode.HOLD : Module.BindMode.TOGGLE);
            }
            return;
        }
        if (setting instanceof com.ghostvisuals.client.module.setting.KeySetting keySetting) {
            if (mx >= rowX + rowW - 60f) {
                bindingKey = bindingKey == keySetting ? null : keySetting;
                bindingModule = null;
            }
            return;
        }
        if (setting instanceof ColorSetting color) {
            float at = mx - rowX;
            if (clickY < rowCenterY) {
                if (at >= rowW - HEX_W) startHex(color);
            } else if (at >= hueAt(color) - 2f) {
                draggedHue = color;
                sliderX = rowX + hueAt(color);
                sliderW = rowW - hueAt(color);
                color.setHue((mx - sliderX) / sliderW);
            } else if (at >= -2f) {
                int[] choices = color.choices();
                int i = Math.min(choices.length - 1, (int) (Math.max(0f, at) / SWATCH_STEP));
                color.set(choices[i]);
            }
        } else if (setting instanceof BooleanSetting bool) {
            bool.toggle();
        } else if (setting instanceof NumberSetting number) {
            draggedSlider = number;
            sliderX = rowX;
            sliderW = rowW;
            number.setPercent((mx - rowX) / rowW);
        } else if (setting instanceof ModeSetting mode) {
            if (dropdown == mode) {
                dropdown = null;
            } else {
                dropdown = mode;
                lastDropdown = mode;
                float boxW = Math.min(116f, rowW * 0.50f);
                ddX = rowX + rowW - boxW;
                ddW = boxW;
                ddH = 22f;
                ddY = rowCenterY - 11f;
            }
        } else if (setting instanceof ActionSetting action && button == 0) {
            action.run();
        }
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (draggingWindow) {
            dragX += (float) (event.x() - grabX);
            dragY += (float) (event.y() - grabY);
            grabX = event.x();
            grabY = event.y();
            dragX = clamp(dragX, -width * 0.5f, width * 0.5f);
            dragY = clamp(dragY, -height * 0.5f, height * 0.5f);
            return true;
        }

        float scale = uiScale();
        float mx = (float) ((event.x() - originX(scale)) / scale);
        if (popup.mouseDragged(mx)) return true;

        if (draggedSlider != null && sliderW > 0f) {
            draggedSlider.setPercent((mx - sliderX) / sliderW);
            return true;
        }
        if (draggedHue != null && sliderW > 0f) {
            draggedHue.setHue((mx - sliderX) / sliderW);
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        popup.mouseReleased();
        draggedSlider = null;
        draggedHue = null;
        draggingWindow = false;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double hAmount, double vAmount) {
        if (paletteOpen || accountOpen) return true;
        float scale = uiScale();
        float mx = (float) ((mouseX - originX(scale)) / scale);
        float my = (float) ((mouseY - originY(scale)) / scale);
        if (popup.isOpen() || ctxOpen) return true;
        if (expandedModule != null) {
            dropdown = null;
            sheetTarget = clamp(sheetTarget - (float) vAmount * 44f, 0f, sheetLimit());
            return true;
        }
        if (mx < gridX - 4f || mx > gridX + gridW + 4f || my < LIST_TOP - 4f || my > LIST_BOTTOM) return false;
        dropdown = null;
        scrollTarget = clamp(scrollTarget - (float) vAmount * 48f, 0f, maxScroll);
        return true;
    }

    @Override
    public void onFilesDrop(List<java.nio.file.Path> files) {
        if (!files.isEmpty() && isCosmeticsView()) cosmetics.drop(files.get(0));
    }

    /** Where a spot of the menu is on the screen: x, y and the size of one unit. */
    float[] onScreen(float x, float y) {
        float scale = uiScale();
        return new float[]{originX(scale) + x * scale, originY(scale) + y * scale, scale};
    }

    /** The window is fully there; things that cannot fade wait for this. */
    boolean settled() {
        return !closing && al > .97f && !(Theme.guiAnimations() && openSec < .4f);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (busy()) return true;
        if (paletteOpen) {
            if (event.isAllowedChatCharacter() && paletteQuery.length() < 40) {
                paletteQuery += event.codepointAsString();
                paletteSel = 0;
                rebuildPalette();
            }
            return true;
        }
        if (hexTarget != null) {
            typeHex(event.codepointAsString());
            return true;
        }
        if (configInputFocused && (isConfigsView() || isCosmeticsView()) && event.isAllowedChatCharacter()) {
            cfgType(event.codepointAsString());
            return true;
        }
        if (searchFocused && event.isAllowedChatCharacter()) {
            searchQuery += event.codepointAsString();
            scrollTarget = 0f;
            resetContent();
            return true;
        }
        return super.charTyped(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (busy()) return true;
        if (hexTarget != null) {
            hexKey(key, (event.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0);
            return true;
        }

        if (bindingEmote) {
            if (key == GLFW.GLFW_KEY_UNKNOWN) return true;
            bindingEmote = false;
            com.ghostvisuals.client.GhostClient.bindEmoteKey(event);
            return true;
        }
        if (bindingHud) {
            if (key == GLFW.GLFW_KEY_UNKNOWN) return true;
            bindingHud = false;
            if (key != GLFW.GLFW_KEY_ESCAPE) com.ghostvisuals.client.GhostClient.bindHudKey(event);
            return true;
        }
        if (accountOpen && key == GLFW.GLFW_KEY_ESCAPE) {
            accountOpen = false;
            return true;
        }
        if (bindingGui) {
            if (key == GLFW.GLFW_KEY_UNKNOWN) return true;
            bindingGui = false;
            if (key != GLFW.GLFW_KEY_ESCAPE) com.ghostvisuals.client.GhostClient.bindGuiKey(event);
            return true;
        }
        if (!paletteOpen && !searchFocused && !configInputFocused && bindingModule == null && bindingKey == null
                && com.ghostvisuals.client.GhostClient.matchesGuiKey(event)) {
            onClose();
            return true;
        }
        if (paletteOpen) return paletteKey(key);
        if (key == GLFW.GLFW_KEY_ESCAPE && dropdown != null) {
            dropdown = null;
            return true;
        }
        if (expandedModule != null && bindingModule == null && bindingKey == null && !searchFocused && key == GLFW.GLFW_KEY_ESCAPE) {
            inspect(null);
            return true;
        }
        if (key == GLFW.GLFW_KEY_K && (event.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0) {
            openPalette();
            return true;
        }

        if (configInputFocused && (isConfigsView() || isCosmeticsView())) {
            if (key == GLFW.GLFW_KEY_V && (event.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0) {
                String clip = Minecraft.getInstance().keyboardHandler.getClipboard();
                if (clip != null) {
                    if (cfgField == F_CODE || cfgField >= F_SKIN) cfgText[cfgField] = ""; // a pasted code or name replaces the old one
                    cfgType(clip.trim());
                }
                return true;
            }
            if (key == GLFW.GLFW_KEY_BACKSPACE) {
                String text = cfgText[cfgField];
                if ((event.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0) text = "";
                if (!text.isEmpty()) text = text.substring(0, text.length() - 1);
                cfgText[cfgField] = text;
                return true;
            }
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                if (cfgField >= F_SKIN) cosmetics.applyName();
                else if (cfgField == F_RENAME) renameConfig();
                else if (cfgField == F_CODE) importConfig();
                else createConfig();
                return true;
            }
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                cfgCancel();
                return true;
            }
        }
        if (isConfigsView() && cfgAsk != ASK_NONE && !searchFocused && key == GLFW.GLFW_KEY_ESCAPE) {
            cfgCancel();
            return true;
        }

        if (ctxOpen && key == GLFW.GLFW_KEY_ESCAPE) {
            ctxOpen = false;
            return true;
        }

        if (bindingKey != null) {
            bindingKey.set(key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_BACKSPACE ? GLFW.GLFW_KEY_UNKNOWN : key);
            bindingKey = null;
            return true;
        }

        if (bindingModule != null) {
            if (key == GLFW.GLFW_KEY_ESCAPE || key == GLFW.GLFW_KEY_BACKSPACE) {
                bindingModule.setKey(GLFW.GLFW_KEY_UNKNOWN);
            } else {
                bindingModule.setKey(key);
            }
            bindingModule = null;
            bindingKey = null;
            return true;
        }

        if (searchFocused) {
            if (key == GLFW.GLFW_KEY_BACKSPACE) {
                if (!searchQuery.isEmpty()) {
                    searchQuery = searchQuery.substring(0, searchQuery.length() - 1);
                    scrollTarget = 0f;
                    resetContent();
                }
                return true;
            }
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_ESCAPE) {
                searchFocused = false;
                return true;
            }
        }

        if (key == GLFW.GLFW_KEY_F && (event.modifiers() & GLFW.GLFW_MOD_CONTROL) != 0) {
            searchFocused = true;
            configInputFocused = false;
            return true;
        }

        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (popup.isOpen()) {
                popup.close();
                return true;
            }
            if (!searchQuery.isEmpty()) {
                searchQuery = "";
                scrollTarget = 0f;
                resetContent();
                return true;
            }
            onClose();
            return true;
        }

        return super.keyPressed(event);
    }

    // ═════════════════════════════════════════════════════════════════
    // Types
    // ═════════════════════════════════════════════════════════════════

    private static final class CardLayout {
        final Module module;
        final float x;
        final float y;
        final float w;
        final float h;

        CardLayout(Module module, float x, float y, float w, float h) {
            this.module = module;
            this.x = x;
            this.y = y;
            this.w = w;
            this.h = h;
        }

        boolean contains(float mx, float my) {
            return mx >= x && mx <= x + w
                    && my >= Math.max(y, LIST_TOP)
                    && my <= Math.min(y + h, LIST_BOTTOM);
        }
    }

    private static final class RowHit {
        final Setting setting;
        final float dy;
        final float h;

        RowHit(Setting setting, float dy, float h) {
            this.setting = setting;
            this.dy = dy;
            this.h = h;
        }
    }
}
