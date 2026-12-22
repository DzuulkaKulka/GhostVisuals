package com.astravisuals.client.hud;

import com.astravisuals.client.gui.AstraMark;
import com.astravisuals.client.gui.Msdf;
import com.astravisuals.client.module.setting.BooleanSetting;
import com.astravisuals.client.module.setting.ModeSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/**
 * The watermark panel. Rows (FPS, XYZ, ...) that are merged into it are drawn inside;
 * its size animates when rows join or leave.
 */
public final class InfoHost extends HudElement {

    public record RowRect(RowElement row, float x, float y, float w, float h) {}

    public final List<RowRect> rects = new ArrayList<>();

    private final BooleanSetting showVersion = option(new BooleanSetting("Show version", true));

    private final ModeSetting layout = option(new ModeSetting("Layout", new String[]{"Top to bottom", "Left to right"}, 0));

    private static final String BRAND = "GhostVisuals";
    private static final float MARK = 13f, MARK_GAP = 2.5f, COL_GAP = 9f, LINE_H = 11f;

    /** Where each docked row goes in the left-to-right layout: offset from the panel corner and width. */
    private record Cell(RowElement row, float x, float y, float w) {}

    private final List<Cell> cells = new ArrayList<>();

    private float targetW;
    private float targetH;
    private float animW;
    private float animH;
    private boolean init;
    private long lastNanos;

    public InfoHost(BooleanSetting vis) {
        super("watermark", "Watermark", vis, H.LEFT, V.TOP, 6f, 6f, null);
    }

    public boolean horizontal() {
        return layout.getIndex() == 1;
    }

    public void setHorizontal(boolean on) {
        layout.setIndex(on ? 1 : 0);
    }

    private float brandWidth() {
        return MARK + MARK_GAP + HudStyle.width(Msdf.Face.MEDIUM, BRAND, HudStyle.TITLE_EM)
                + (showVersion.get() ? 5f + HudStyle.width(Msdf.Face.REGULAR, com.astravisuals.client.Version.get(), HudStyle.SMALL_EM) : 0f);
    }

    /** Widest line allowed, so a long row of values wraps before it runs under the island or off screen. */
    private float maxLine(Minecraft mc) {
        int screen = mc.getWindow().getGuiScaledWidth();
        boolean besideIsland = ha == H.LEFT && va == V.TOP && oy < 24f && HudManager.get().island().isShown();
        float room = besideIsland ? screen / 2f - 80f - ox : screen - 12f;
        return Math.max(120f, room / Math.max(.1f, scale));
    }

    private void flow(Minecraft mc, List<RowElement> rows) {
        cells.clear();
        float limit = maxLine(mc);
        float x = HudStyle.PAD_X, y = HudStyle.PAD_Y, widest = 0f;
        if (header()) {
            x += brandWidth();
            widest = x;
        }
        for (RowElement r : rows) {
            float cw = (r.showLabel.get() ? r.labelW + 4f : 0f) + r.valueW;
            boolean first = x <= HudStyle.PAD_X;
            float at = first ? x : x + COL_GAP;
            if (!first && at + cw + HudStyle.PAD_X > limit) {
                at = HudStyle.PAD_X;
                y += LINE_H;
            }
            cells.add(new Cell(r, at, y, cw));
            x = at + cw;
            widest = Math.max(widest, x);
        }
        targetW = widest + HudStyle.PAD_X;
        targetH = y + LINE_H + HudStyle.PAD_Y;
    }

    private void brand(GuiGraphicsExtractor ctx, float x, float mid, float alpha) {
        AstraMark.small(ctx, x + MARK / 2f - .5f, mid, MARK, alpha);
        float tx = x + MARK + MARK_GAP;
        HudStyle.text(ctx, Msdf.Face.MEDIUM, BRAND, tx, mid, HudStyle.a(HudStyle.INK, alpha), HudStyle.TITLE_EM);
        if (showVersion.get()) {
            HudStyle.text(ctx, Msdf.Face.REGULAR, com.astravisuals.client.Version.get(),
                    tx + HudStyle.width(Msdf.Face.MEDIUM, BRAND, HudStyle.TITLE_EM) + 5f, mid,
                    HudStyle.a(HudStyle.MUTED, alpha), HudStyle.SMALL_EM);
        }
    }

    private boolean header() {
        return visible.get();
    }

    private List<RowElement> docked() {
        return HudManager.get().dockedRows(id);
    }

    @Override
    public boolean isShown() {
        return header() || !docked().isEmpty();
    }

    @Override
    public void measure(Minecraft mc, boolean editor) {
        List<RowElement> rows = docked();
        float labelW = 0f, valueW = 0f;
        for (RowElement r : rows) {
            r.measureText(mc, editor);
            labelW = Math.max(labelW, r.labelW);
            valueW = Math.max(valueW, r.valueW);
        }

        float headW = header() ? brandWidth() : 0f;
        float rowsW = 0f;
        for (RowElement r : rows) {
            rowsW = Math.max(rowsW, r.showLabel.get() ? labelW + 5f + r.valueW : r.valueW);
        }

        targetW = HudStyle.PAD_X * 2f + Math.max(headW, rowsW);
        targetH = HudStyle.PAD_Y * 2f + (header() ? LINE_H : 0f)
                + (header() && !rows.isEmpty() ? 1.5f : 0f) + rows.size() * HudStyle.ROW_H;
        if (horizontal()) flow(mc, rows);

        long now = System.nanoTime();
        float dt = lastNanos == 0L ? 1f / 60f : Math.min(0.1f, (now - lastNanos) / 1_000_000_000f);
        lastNanos = now;
        if (!init) {
            animW = targetW;
            animH = targetH;
            init = true;
        }
        float k = 1f - (float) Math.exp(-16f * dt);
        animW += (targetW - animW) * k;
        animH += (targetH - animH) * k;
        if (Math.abs(targetW - animW) < 0.05f) animW = targetW;
        if (Math.abs(targetH - animH) < 0.05f) animH = targetH;
        w = animW;
        h = animH;
    }

    @Override
    public void draw(GuiGraphicsExtractor ctx, float x, float y, float alpha, float dt, boolean editor) {
        Minecraft mc = Minecraft.getInstance();
        rects.clear();

        HudStyle.panel(ctx, x, y, w, h, alpha);

        if (horizontal()) {
            if (header()) brand(ctx, x + HudStyle.PAD_X, y + HudStyle.PAD_Y + LINE_H / 2f, alpha);
            for (Cell c : cells) {
                RowElement r = c.row();
                float cx = x + c.x();
                r.drawText(ctx, mc, editor, cx, cx + r.labelW + 4f, y + c.y() + LINE_H / 2f,
                        alpha * Math.max(0.15f, r.dockAlpha));
                rects.add(new RowRect(r, x + (c.x() - HudStyle.PAD_X) * scale, y + c.y() * scale,
                        (c.w() + HudStyle.PAD_X * 2f) * scale, LINE_H * scale));
            }
            return;
        }

        List<RowElement> rows = docked();
        float labelW = 0f;
        for (RowElement r : rows) if (r.showLabel.get()) labelW = Math.max(labelW, r.labelW);

        float cy = y + HudStyle.PAD_Y;
        if (header()) {
            brand(ctx, x + HudStyle.PAD_X, cy + LINE_H / 2f, alpha);
            cy += LINE_H;
            if (!rows.isEmpty()) {
                cy += 1.5f;
            }
        }

        for (RowElement r : rows) {
            float a = alpha * Math.max(0.15f, r.dockAlpha);
            float mid = cy + HudStyle.ROW_H / 2f;
            r.drawText(ctx, mc, editor, x + HudStyle.PAD_X, x + HudStyle.PAD_X + labelW + 5f, mid, a);
            // stored in screen space so the editor can hit-test scaled panels
            rects.add(new RowRect(r, x, y + (cy - y) * scale, w * scale, HudStyle.ROW_H * scale));
            cy += HudStyle.ROW_H;
        }
    }
}
