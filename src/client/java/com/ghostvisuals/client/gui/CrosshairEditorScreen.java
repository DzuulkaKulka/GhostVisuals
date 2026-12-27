package com.ghostvisuals.client.gui;

import com.ghostvisuals.client.Lang;
import com.ghostvisuals.client.config.ConfigManager;
import com.ghostvisuals.client.crosshair.CrosshairArt;
import com.ghostvisuals.client.hud.HudStyle;
import com.ghostvisuals.client.module.Crosshair;
import com.ghostvisuals.client.module.setting.BooleanSetting;
import com.ghostvisuals.client.module.setting.ColorSetting;
import com.ghostvisuals.client.module.setting.NumberSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.function.IntConsumer;

import static com.ghostvisuals.client.crosshair.CrosshairArt.N;

/** Where a crosshair is drawn: a grid of pixels, tools, colours, ready drawings and a live preview. */
public class CrosshairEditorScreen extends Screen {
    private static final int INK = 0xFFFAFAFA, MUTED = 0xFF9A9DA5;
    private static final int W = 420, H = 274;
    private static final int CELL = 7, GRID = N * CELL, GX = 12, GY = 32;
    private static final int TX = GX + GRID + 8, TW = 60;
    private static final int CX = TX + TW + 10, CW = W - 12 - CX, SV_H = 52;
    private static final int HUE_Y = GY + SV_H + 5, ALPHA_Y = HUE_Y + 12, HEX_Y = ALPHA_Y + 13, SWATCH_Y = HEX_Y + 20;
    private static final int PRESET_Y = SWATCH_Y + 32, PRESET = 19;
    private static final int BY = GY + GRID + 9, TILE = 46;

    private static final int PENCIL = 0, ERASER = 1, FILL = 2, LINE = 3, BOX = 4, CIRCLE = 5, PICK = 6;
    private static final String[] TOOLS = {"Pencil", "Eraser", "Fill", "Line", "Square", "Circle", "Pick color"};
    private static final String[] MIRRORS = {"Mirror: off", "Mirror: left/right", "Mirror: up/down", "Mirror: both"};
    private static final int[] SWATCHES = {0xFFFFFF, 0x000000, 0xFF4455, 0xFF9F1C, 0xFFE14D, 0x55FF88, 0x3DF5FF, 0x4D8DFF, 0xA66BFF, 0xFF77CC};
    private static final int MOST_UNDO = 100;

    /** What the mouse is dragging. */
    private enum Drag { NONE, DRAW, SHAPE, COLOR, HUE, ALPHA, SIZE, OPACITY }

    private final Screen parent;
    private final Crosshair module;
    private final ArrayDeque<int[]> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();
    private final int[][] thumbs = new int[CrosshairArt.presets()][];

    private float left, top, scale = 1f;
    private int tool = PENCIL, mirror;
    private float hue, sat, val = 1f, alpha = 1f;
    private String hex;
    private Drag drag = Drag.NONE;
    private int from = -1, last = -1;
    private boolean erasing;
    private String note = "";
    private long noteUntil;

    public CrosshairEditorScreen(Screen parent, Crosshair module) {
        super(Component.literal(Lang.t("Crosshair editor")));
        this.parent = parent;
        this.module = module;
        for (int i = 0; i < thumbs.length; i++) thumbs[i] = CrosshairArt.runs(CrosshairArt.preset(i, INK), false);
        for (int c : module.art.get()) {
            if (c >>> 24 == 0) continue;
            pick(c);
            break;
        }
    }

    @Override
    protected void init() {
        scale = Math.min(1f, Math.min((width - 6f) / W, (height - 6f) / H));
        left = Math.round((width - W * scale) / 2f);
        top = Math.round((height - H * scale) / 2f);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        if (ConfigManager.isAutoSave()) ConfigManager.save();
        Minecraft.getInstance().gui.setScreen(parent);
    }

    private int color() {
        return Math.round(alpha * 255f) << 24 | java.awt.Color.HSBtoRGB(hue, sat, val) & 0xFFFFFF;
    }

    private void pick(int argb) {
        rgb(argb);
        alpha = Math.max(.1f, (argb >>> 24) / 255f);
    }

    private void rgb(int rgb) {
        float[] c = java.awt.Color.RGBtoHSB(rgb >> 16 & 0xFF, rgb >> 8 & 0xFF, rgb & 0xFF, null);
        if (c[1] > 0f && c[2] > 0f) hue = c[0];
        sat = c[1];
        val = c[2];
    }

    private void say(String text) {
        note = Lang.t(text);
        noteUntil = System.currentTimeMillis() + 2500;
    }

    // ── Drawing ───────────────────────────────────────────────────────

    @Override
    public void extractBackground(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        ctx.fill(0, 0, width, height, 0x66000000);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor ctx, int mouseX, int mouseY, float delta) {
        float mx = (mouseX - left) / scale, my = (mouseY - top) / scale;
        var pose = ctx.pose();
        pose.pushMatrix();
        pose.translate(left, top);
        pose.scale(scale, scale);
        if (Theme.background() != 0) RenderUtils.shadow(ctx, 0, 0, W, H, 14f, 24, 0x000000, .55f);
        HudStyle.surface(ctx, 0, 0, W, H, 14f, 0xF7131316, 1f);
        text(ctx, Lang.t("Crosshair editor"), 12, 16, INK, 15f);
        if (System.currentTimeMillis() < noteUntil) {
            RenderUtils.textRight(ctx, Msdf.Face.MEDIUM, note, W - 62, 16, MUTED, 10f / 11f);
        }
        button(ctx, Lang.t("Done"), W - 52, 8, 40, 16, mx, my, true);

        canvas(ctx, mx, my);
        for (int i = 0; i < TOOLS.length; i++) button(ctx, Lang.t(TOOLS[i]), TX, GY + i * 17, TW, 15, mx, my, tool == i);
        button(ctx, "", TX, mirrorY(), TW, 15, mx, my, mirror != 0);
        fit(ctx, Lang.t(MIRRORS[mirror]), TX + TW / 2f, mirrorY() + 7.5f, TW - 6f, INK);
        button(ctx, Lang.t("Undo"), TX, mirrorY() + 17, 29, 15, mx, my, false);
        button(ctx, Lang.t("Redo"), TX + 31, mirrorY() + 17, 29, 15, mx, my, false);
        button(ctx, Lang.t("Clear all"), TX, mirrorY() + 34, TW, 15, mx, my, false);

        colours(ctx, mx, my);
        text(ctx, Lang.t("Presets"), CX, PRESET_Y - 7, MUTED, 9f);
        for (int i = 0; i < thumbs.length; i++) {
            int x = presetX(i), y = presetY(i);
            button(ctx, "", x, y, PRESET - 2, PRESET - 2, mx, my, false);
            runs(ctx, thumbs[i], x + (PRESET - 2 - N) / 2f, y + (PRESET - 2 - N) / 2f, 1f);
        }
        bottom(ctx, mx, my);
        pose.popMatrix();
        super.extractRenderState(ctx, mouseX, mouseY, delta);
    }

    private void canvas(GuiGraphicsExtractor ctx, float mx, float my) {
        ctx.fill(GX - 1, GY - 1, GX + GRID + 1, GY + GRID + 1, 0xFF45474F);
        ctx.fill(GX, GY, GX + GRID, GY + GRID, 0xFF17181C);
        int mid = N / 2 * CELL;
        ctx.fill(GX + mid, GY, GX + mid + CELL, GY + GRID, 0xFF23252C);
        ctx.fill(GX, GY + mid, GX + GRID, GY + mid + CELL, 0xFF23252C);
        ctx.fill(GX + mid, GY + mid, GX + mid + CELL, GY + mid + CELL, 0xFF30333C);
        int[] r = CrosshairArt.runs(module.art.get(), false);
        for (int i = 0; i < r.length; i += 4) {
            ctx.fill(GX + r[i] * CELL, GY + r[i + 1] * CELL, GX + (r[i] + r[i + 2]) * CELL, GY + (r[i + 1] + 1) * CELL, r[i + 3]);
        }
        for (int i = 1; i < N; i++) {
            float at = i * CELL;
            RenderUtils.rounded(ctx, GX + at, GY, Sdf.px(ctx), GRID, 0f, 0x1EFFFFFF);
            RenderUtils.rounded(ctx, GX, GY + at, GRID, Sdf.px(ctx), 0f, 0x1EFFFFFF);
        }
        // the shape that is being pulled out, or the cells under the pointer
        int over = cell(mx, my, drag == Drag.SHAPE);
        if (over < 0) return;
        int ghost = erasing || tool == ERASER ? 0x70FF5566 : tool == PICK ? 0x60FFFFFF : color() & 0xFFFFFF | 0xA0000000;
        shape(drag == Drag.SHAPE ? from : over, over, c -> {
            int x = GX + c % N * CELL, y = GY + c / N * CELL;
            ctx.fill(x, y, x + CELL, y + CELL, ghost);
        });
        if (drag == Drag.NONE) {
            RenderUtils.border(ctx, GX + over % N * CELL, GY + over / N * CELL, CELL, CELL, 0f, 0xE0FFFFFF, 1f);
        }
    }

    private void colours(GuiGraphicsExtractor ctx, float mx, float my) {
        int pure = java.awt.Color.HSBtoRGB(hue, 1f, 1f);
        Sdf.drawH(ctx, CX, GY, CW, SV_H, 4f, 0xFFFFFFFF, pure);
        RenderUtils.roundedGradient(ctx, CX, GY, CW, SV_H, 4f, 0x06000000, 0xFF000000);
        RenderUtils.border(ctx, CX + sat * CW - 3f, GY + (1f - val) * SV_H - 3f, 6f, 6f, 3f, 0xFF000000, 2f);
        RenderUtils.border(ctx, CX + sat * CW - 3f, GY + (1f - val) * SV_H - 3f, 6f, 6f, 3f, 0xFFFFFFFF, 1f);
        int[] rainbow = new int[13];
        for (int i = 0; i < rainbow.length; i++) rainbow[i] = java.awt.Color.HSBtoRGB(i / 12f, 1f, 1f);
        Sdf.drawStops(ctx, CX, HUE_Y, CW, 8f, 4f, rainbow);
        knob(ctx, CX + hue * CW, HUE_Y + 4f);
        RenderUtils.rounded(ctx, CX, ALPHA_Y, CW, 8f, 4f, 0xFF3A3C42);
        Sdf.drawH(ctx, CX, ALPHA_Y, CW, 8f, 4f, color() & 0xFFFFFF | 0x10000000, color() | 0xFF000000);
        knob(ctx, CX + alpha * CW, ALPHA_Y + 4f);

        RenderUtils.rounded(ctx, CX, HEX_Y, 15f, 15f, 4f, 0xFF3A3C42);
        RenderUtils.rounded(ctx, CX, HEX_Y, 15f, 15f, 4f, color());
        if (Theme.background() == 0) MenuDraw.field(ctx, CX + 19, HEX_Y, 62f, 15f, hex != null);
        else RenderUtils.rounded(ctx, CX + 19, HEX_Y, 62f, 15f, 5f, hex != null ? 0x40FFFFFF : 0x22FFFFFF);
        boolean blink = hex != null && System.currentTimeMillis() / 500 % 2 == 0;
        text(ctx, "#" + (hex != null ? hex + (blink ? "|" : "") : String.format("%06X", color() & 0xFFFFFF)), CX + 25, HEX_Y + 7.5f, INK, 10f);
        text(ctx, Math.round(alpha * 100f) + "%", CX + 87, HEX_Y + 7.5f, MUTED, 10f);
        for (int i = 0; i < SWATCHES.length; i++) {
            float x = swatchX(i);
            boolean over = MenuDraw.inside(mx, my, x, SWATCH_Y, 11f, 11f);
            RenderUtils.rounded(ctx, x, SWATCH_Y, 11f, 11f, 3f, 0xFF000000 | SWATCHES[i]);
            RenderUtils.border(ctx, x, SWATCH_Y, 11f, 11f, 3f, over ? 0xFFFFFFFF : 0x50FFFFFF, .7f);
        }
    }

    private static void knob(GuiGraphicsExtractor ctx, float cx, float cy) {
        RenderUtils.rounded(ctx, cx - 5f, cy - 5f, 10f, 10f, 5f, 0xFF17181C);
        RenderUtils.rounded(ctx, cx - 4f, cy - 4f, 8f, 8f, 4f, 0xFFFFFFFF);
    }

    /** The crosshair in its real size over a dark, a colourful and a bright place, and how it is shown. */
    private void bottom(GuiGraphicsExtractor ctx, float mx, float my) {
        int[][] places = {{0xFF14161D, 0xFF2A2D36}, {0xFF6FA8E8, 0xFF5B9A45}, {0xFFF4F7FA, 0xFFD5DEE6}};
        float gui = (float) Minecraft.getInstance().getWindow().getGuiScale() * scale;
        for (int i = 0; i < places.length; i++) {
            int x = GX + i * (TILE + 4);
            RenderUtils.roundedGradient(ctx, x, BY, TILE, TILE, 6f, places[i][0], places[i][1]);
            var pose = ctx.pose();
            pose.pushMatrix();
            pose.translate(x + TILE / 2f, BY + TILE / 2f);
            pose.scale(1f / gui, 1f / gui);
            int cell = Math.round(module.size.get()), half = N * cell / 2;
            module.paint(ctx, -half, -half, cell, i == 1 && module.onTarget.get(), Math.round((TILE / 2f - 1f) * gui));
            pose.popMatrix();
        }
        slider(ctx, module.size, "Pixel size", Math.round(module.size.get()) + " px", BY);
        slider(ctx, module.opacity, "Opacity", Math.round(module.opacity.get() * 100f) + "%", BY + 24);
        check(ctx, module.outline, "Dark outline", BY, mx, my);
        check(ctx, module.onTarget, "Color on target", BY + 16, mx, my);
        button(ctx, Lang.t("Copy code"), CX, BY + 32, 47, 15, mx, my, false);
        button(ctx, Lang.t("Paste code"), CX + 50, BY + 32, 47, 15, mx, my, false);
        for (int i = 0; i < 4; i++) {
            button(ctx, "", arrowX(i), BY + 32, 10, 15, mx, my, false);
            float cx = arrowX(i) + 5f, cy = BY + 39.5f, d = i % 2 == 0 ? 1.2f : -1.2f;
            boolean side = i < 2;
            for (int e = -1; e <= 1; e += 2) {
                if (side) RenderUtils.line(ctx, cx - d, cy, cx + d, cy + e * 2.4f, INK);
                else RenderUtils.line(ctx, cx, cy - d, cx + e * 2.4f, cy + d, INK);
            }
        }
    }

    private void slider(GuiGraphicsExtractor ctx, NumberSetting n, String name, String value, int y) {
        float x = sliderX(), w = sliderW(), t = (n.get() - n.minValue()) / (n.maxValue() - n.minValue());
        text(ctx, Lang.t(name), x, y + 5, MUTED, 9f);
        RenderUtils.textRight(ctx, Msdf.Face.MEDIUM, value, x + w, y + 5, INK, 9f / 11f);
        RenderUtils.rounded(ctx, x, y + 14, w, 3f, 1.5f, 0x38FFFFFF);
        RenderUtils.rounded(ctx, x, y + 14, Math.max(3f, w * t), 3f, 1.5f, 0xFFFAFAFA);
        knob(ctx, x + w * t, y + 15.5f);
    }

    private void check(GuiGraphicsExtractor ctx, BooleanSetting b, String name, int y, float mx, float my) {
        RenderUtils.toggle(ctx, CX + CW - 22, y, 22f, 12f, b.get() ? 1f : 0f, Theme.accent(),
                MenuDraw.inside(mx, my, CX, y - 1, CW, 14) ? 0xFF55575F : 0xFF3A3C42);
        text(ctx, Lang.t(name), CX, y + 6, INK, 10f);
    }

    private static void runs(GuiGraphicsExtractor ctx, int[] r, float x, float y, float cell) {
        for (int i = 0; i < r.length; i += 4) {
            RenderUtils.rounded(ctx, x + r[i] * cell, y + r[i + 1] * cell, r[i + 2] * cell, cell, 0f, r[i + 3]);
        }
    }

    private static void text(GuiGraphicsExtractor ctx, String value, float x, float cy, int color, float size) {
        RenderUtils.textCentered(ctx, Msdf.Face.MEDIUM, value, x, cy, color, size / 11f);
    }

    /** Text made smaller when it is too long for its place. */
    private static void fit(GuiGraphicsExtractor ctx, String label, float cx, float cy, float room, int color) {
        float size = 9.5f / 11f, w = RenderUtils.stringWidth(Msdf.Face.MEDIUM, label) * size;
        RenderUtils.textCenteredX(ctx, Msdf.Face.MEDIUM, label, cx, cy, color, w > room ? size * room / w : size);
    }

    private static void button(GuiGraphicsExtractor ctx, String label, int x, int y, int w, int h, float mx, float my, boolean on) {
        boolean over = MenuDraw.inside(mx, my, x, y, w, h);
        if (Theme.background() == 0 && on) RenderUtils.rounded(ctx, x, y, w, h, 5f, over ? 0xFF55585F : 0xFF484A52);
        else if (Theme.background() == 0) Glass.solidCard(ctx, x, y, w, h, 5f, over ? 1f : 0f, 0f, 1f);
        else RenderUtils.rounded(ctx, x, y, w, h, 5f, on ? over ? 0x70FFFFFF : 0x58FFFFFF : over ? 0x48FFFFFF : 0x1CFFFFFF);
        if (!label.isEmpty()) fit(ctx, label, x + w / 2f, y + h / 2f, w - 6f, INK);
    }

    // ── Places ────────────────────────────────────────────────────────

    private static int mirrorY() {
        return GY + TOOLS.length * 17 + 6;
    }

    private static float swatchX(int i) {
        return CX + i * (CW - 11f) / (SWATCHES.length - 1);
    }

    private static int presetX(int i) {
        return CX + i % 7 * PRESET + i % 7 * (CW - 7 * PRESET + 2) / 6;
    }

    private static int presetY(int i) {
        return PRESET_Y + i / 7 * PRESET;
    }

    private static int arrowX(int i) {
        return CX + CW - 43 + i * 11;
    }

    private static float sliderX() {
        return GX + 3 * (TILE + 4) + 6;
    }

    private static float sliderW() {
        return CX - 14 - sliderX();
    }

    private static int cell(double mx, double my, boolean clamp) {
        int x = (int) Math.floor((mx - GX) / CELL), y = (int) Math.floor((my - GY) / CELL);
        if (clamp) return CrosshairArt.at(Math.clamp(x, 0, N - 1), Math.clamp(y, 0, N - 1));
        return x < 0 || y < 0 || x >= N || y >= N ? -1 : CrosshairArt.at(x, y);
    }

    // ── Changing the drawing ──────────────────────────────────────────

    /** The cells of the chosen tool between two points, with their reflections. */
    private void shape(int a, int b, IntConsumer out) {
        IntConsumer all = c -> CrosshairArt.mirrored(c, tool == PICK || tool == FILL && !erasing ? 0 : mirror, out);
        switch (tool) {
            case LINE -> CrosshairArt.line(a, b, all);
            case BOX -> CrosshairArt.box(a, b, all);
            case CIRCLE -> CrosshairArt.ellipse(a, b, all);
            default -> all.accept(b);
        }
    }

    /** Remembers the drawing before a change. */
    private int[] change() {
        undo.push(module.art.get());
        if (undo.size() > MOST_UNDO) undo.removeLast();
        redo.clear();
        return module.art.get().clone();
    }

    private void put(int[] art) {
        if (Arrays.equals(art, module.art.get())) return;
        change();
        module.art.set(art);
    }

    private void step(ArrayDeque<int[]> back, ArrayDeque<int[]> forth) {
        if (back.isEmpty()) return;
        forth.push(module.art.get());
        module.art.set(back.pop());
    }

    private void stroke(int to) {
        int[] art = module.art.get().clone();
        int c = erasing || tool == ERASER ? 0 : color();
        CrosshairArt.line(last, to, at -> CrosshairArt.mirrored(at, mirror, m -> art[m] = c));
        module.art.set(art);
        last = to;
    }

    private void canvasClick(int cell, int button) {
        int here = module.art.get()[cell];
        if (button == 2 || tool == PICK && button == 0) {
            if (here != 0) pick(here);
            if (tool == PICK && here != 0) tool = PENCIL;
            return;
        }
        erasing = button == 1;
        if (tool == FILL && !erasing) {
            int[] art = change();
            CrosshairArt.mirrored(cell, mirror, c -> CrosshairArt.fill(art, c, color()));
            module.art.set(art);
        } else if (tool >= LINE && tool <= CIRCLE) {
            from = cell;
            drag = Drag.SHAPE;
        } else {
            change();
            last = cell;
            drag = Drag.DRAW;
            stroke(cell);
        }
    }

    private void slide(double mx, double my) {
        float t = (float) Math.clamp((mx - CX) / CW, 0, 1), s = (float) Math.clamp((mx - sliderX()) / sliderW(), 0, 1);
        switch (drag) {
            case COLOR -> {
                sat = t;
                val = 1f - (float) Math.clamp((my - GY) / SV_H, 0, 1);
            }
            case HUE -> hue = Math.min(t, .999f);
            case ALPHA -> alpha = Math.max(.1f, t);
            case SIZE -> set(module.size, s);
            case OPACITY -> set(module.opacity, s);
            case DRAW -> {
                int c = cell(mx, my, true);
                if (c != last) stroke(c);
            }
            default -> {}
        }
    }

    private static void set(NumberSetting n, float t) {
        n.set(n.minValue() + (n.maxValue() - n.minValue()) * t);
    }

    private void hexDone() {
        int rgb = hex == null ? -1 : ColorSetting.parseHex(hex);
        if (rgb >= 0) rgb(rgb);
        hex = null;
    }

    private void paste() {
        String text = Minecraft.getInstance().keyboardHandler.getClipboard();
        int[] art = CrosshairArt.read(text);
        int rgb = ColorSetting.parseHex(text);
        if (art != null) {
            put(art);
            say("Crosshair pasted");
        } else if (rgb >= 0) {
            rgb(rgb);
            hex = null;
        } else {
            say("There is no crosshair code to paste");
        }
    }

    private void copy() {
        Minecraft.getInstance().keyboardHandler.setClipboard(CrosshairArt.write(module.art.get()));
        say("Code copied");
    }

    // ── Input ─────────────────────────────────────────────────────────

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean consumed) {
        double mx = (event.x() - left) / scale, my = (event.y() - top) / scale;
        int cell = cell(mx, my, false);
        boolean toHex = MenuDraw.inside(mx, my, CX + 19, HEX_Y, 62, 15);
        if (!toHex) hexDone();
        if (cell >= 0) {
            if (drag == Drag.NONE) canvasClick(cell, event.button());
            return true;
        }
        if (event.button() != 0) return super.mouseClicked(event, consumed);
        if (toHex) {
            hex = "";
            return true;
        }
        Drag slider = MenuDraw.inside(mx, my, CX, GY, CW, SV_H) ? Drag.COLOR
                : MenuDraw.inside(mx, my, CX - 4, HUE_Y - 2, CW + 8, 12) ? Drag.HUE
                : MenuDraw.inside(mx, my, CX - 4, ALPHA_Y - 2, CW + 8, 12) ? Drag.ALPHA
                : MenuDraw.inside(mx, my, sliderX() - 4, BY + 9, sliderW() + 8, 13) ? Drag.SIZE
                : MenuDraw.inside(mx, my, sliderX() - 4, BY + 33, sliderW() + 8, 13) ? Drag.OPACITY : Drag.NONE;
        if (slider != Drag.NONE) {
            drag = slider;
            slide(mx, my);
            return true;
        }
        if (press(mx, my)) {
            MenuDraw.click();
            return true;
        }
        return super.mouseClicked(event, consumed);
    }

    private boolean press(double mx, double my) {
        if (MenuDraw.inside(mx, my, W - 52, 8, 40, 16)) {
            onClose();
            return true;
        }
        for (int i = 0; i < TOOLS.length; i++) {
            if (!MenuDraw.inside(mx, my, TX, GY + i * 17, TW, 15)) continue;
            tool = i;
            return true;
        }
        int y = mirrorY();
        if (MenuDraw.inside(mx, my, TX, y, TW, 15)) mirror = (mirror + 1) % 4;
        else if (MenuDraw.inside(mx, my, TX, y + 17, 29, 15)) step(undo, redo);
        else if (MenuDraw.inside(mx, my, TX + 31, y + 17, 29, 15)) step(redo, undo);
        else if (MenuDraw.inside(mx, my, TX, y + 34, TW, 15)) put(new int[CrosshairArt.CELLS]);
        else if (MenuDraw.inside(mx, my, CX, BY - 1, CW, 14)) module.outline.set(!module.outline.get());
        else if (MenuDraw.inside(mx, my, CX, BY + 15, CW, 14)) module.onTarget.set(!module.onTarget.get());
        else if (MenuDraw.inside(mx, my, CX, BY + 32, 47, 15)) copy();
        else if (MenuDraw.inside(mx, my, CX + 50, BY + 32, 47, 15)) paste();
        else {
            for (int i = 0; i < 4; i++) {
                if (!MenuDraw.inside(mx, my, arrowX(i), BY + 32, 10, 15)) continue;
                put(CrosshairArt.moved(module.art.get(), i == 0 ? -1 : i == 1 ? 1 : 0, i == 2 ? -1 : i == 3 ? 1 : 0));
                return true;
            }
            for (int i = 0; i < SWATCHES.length; i++) {
                if (!MenuDraw.inside(mx, my, swatchX(i), SWATCH_Y, 11, 11)) continue;
                rgb(SWATCHES[i]);
                return true;
            }
            for (int i = 0; i < thumbs.length; i++) {
                if (!MenuDraw.inside(mx, my, presetX(i), presetY(i), PRESET - 2, PRESET - 2)) continue;
                put(CrosshairArt.preset(i, color()));
                return true;
            }
            return false;
        }
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (drag == Drag.NONE) return super.mouseDragged(event, dx, dy);
        slide((event.x() - left) / scale, (event.y() - top) / scale);
        return true;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (drag == Drag.SHAPE) {
            int to = cell((event.x() - left) / scale, (event.y() - top) / scale, true), c = erasing ? 0 : color();
            int[] art = change();
            shape(from, to, at -> art[at] = c);
            module.art.set(art);
        }
        boolean was = drag != Drag.NONE;
        drag = Drag.NONE;
        erasing = false;
        return was || super.mouseReleased(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.hasControlDown() && drag == Drag.NONE) {
            switch (event.key()) {
                case GLFW.GLFW_KEY_Z -> step(event.hasShiftDown() ? redo : undo, event.hasShiftDown() ? undo : redo);
                case GLFW.GLFW_KEY_Y -> step(redo, undo);
                case GLFW.GLFW_KEY_C -> copy();
                case GLFW.GLFW_KEY_V -> paste();
                default -> {
                    return super.keyPressed(event);
                }
            }
            return true;
        }
        if (hex != null) {
            if (event.key() == GLFW.GLFW_KEY_BACKSPACE) hex = hex.isEmpty() ? hex : hex.substring(0, hex.length() - 1);
            else if (event.key() == GLFW.GLFW_KEY_ENTER || event.key() == GLFW.GLFW_KEY_KP_ENTER) hexDone();
            else if (event.key() == GLFW.GLFW_KEY_ESCAPE) hex = null;
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (hex == null) return super.charTyped(event);
        String typed = event.codepointAsString().toUpperCase(java.util.Locale.ROOT);
        if (typed.matches("[0-9A-F]") && hex.length() < 6) hex += typed;
        if (hex.length() == 6) hexDone();
        return true;
    }
}
