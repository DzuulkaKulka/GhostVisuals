package com.astravisuals.client.hud;

import com.astravisuals.client.gui.Msdf;
import com.astravisuals.client.module.setting.BooleanSetting;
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

    private float targetW;
    private float targetH;
    private float animW;
    private float animH;
    private boolean init;
    private long lastNanos;

    public InfoHost(BooleanSetting vis) {
        super("watermark", "Watermark", vis, H.LEFT, V.TOP, 6f, 6f, null);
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

        float headW = header()
                ? HudStyle.width(Msdf.Face.MEDIUM, "Ghost", HudStyle.TITLE_EM)
                + (showVersion.get() ? 6f + HudStyle.width(Msdf.Face.REGULAR, com.astravisuals.client.Version.get(), HudStyle.SMALL_EM) : 0f)
                : 0f;
        float rowsW = 0f;
        for (RowElement r : rows) {
            rowsW = Math.max(rowsW, r.showLabel.get() ? labelW + 5f + r.valueW : r.valueW);
        }

        targetW = HudStyle.PAD_X * 2f + Math.max(headW, rowsW);
        targetH = HudStyle.PAD_Y * 2f + (header() ? 10f : 0f)
                + (header() && !rows.isEmpty() ? 1.5f : 0f) + rows.size() * HudStyle.ROW_H;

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

        List<RowElement> rows = docked();
        float labelW = 0f;
        for (RowElement r : rows) if (r.showLabel.get()) labelW = Math.max(labelW, r.labelW);

        float cy = y + HudStyle.PAD_Y;
        if (header()) {
            float mid = cy + 5f;
            HudStyle.text(ctx, Msdf.Face.MEDIUM, "Ghost", x + HudStyle.PAD_X, mid,
                    HudStyle.a(HudStyle.INK, alpha), HudStyle.TITLE_EM);
            float tw = HudStyle.width(Msdf.Face.MEDIUM, "Ghost", HudStyle.TITLE_EM);
            if (showVersion.get()) {
                HudStyle.text(ctx, Msdf.Face.REGULAR, com.astravisuals.client.Version.get(), x + HudStyle.PAD_X + tw + 6f, mid,
                        HudStyle.a(HudStyle.MUTED, alpha), HudStyle.SMALL_EM);
            }
            cy += 10f;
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
