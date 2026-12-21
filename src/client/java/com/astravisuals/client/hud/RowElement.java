package com.astravisuals.client.hud;

import com.astravisuals.client.gui.Msdf;
import com.astravisuals.client.module.setting.BooleanSetting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/**
 * A single "label value" line (FPS, XYZ, ...). Either drawn inside the info panel it is merged into,
 * or as its own small panel once detached.
 */
public abstract class RowElement extends HudElement {

    /** 1 while merged into a panel, 0 while standalone (animated). */
    public float dockAlpha;

    public final BooleanSetting showLabel = option(new BooleanSetting("Show label", true));

    public float labelW;
    public float valueW;
    private float reservedWidth;
    private long shrinkAfter;

    protected RowElement(String id, String name, BooleanSetting visible,
                         H ha, V va, float ox, float oy, String dock) {
        super(id, name, visible, ha, va, ox, oy, dock);
        this.dockAlpha = dock != null ? 1f : 0f;
    }

    @Override
    public boolean dockable() {
        return true;
    }

    protected abstract String label(Minecraft mc, boolean editor);

    protected abstract String value(Minecraft mc, boolean editor);

    /** Updates the cached text widths (called for every shown row, docked or not). */
    public void measureText(Minecraft mc, boolean editor) {
        labelW = showLabel.get() ? HudStyle.width(Msdf.Face.MEDIUM, label(mc, editor), HudStyle.ROW_EM) : 0f;
        float measured = HudStyle.width(Msdf.Face.MEDIUM, value(mc, editor), HudStyle.ROW_EM);
        // Keep a little spare space for proportional digits and short changes in speed.
        long now = System.nanoTime();
        if (measured > reservedWidth || now >= shrinkAfter) {
            reservedWidth = (float) Math.ceil(measured / 4f) * 4f;
        }
        if (measured >= reservedWidth - 4f) shrinkAfter = now + 1_500_000_000L;
        valueW = reservedWidth;
    }

    @Override
    public void measure(Minecraft mc, boolean editor) {
        measureText(mc, editor);
        w = HudStyle.PAD_X * 2f + (showLabel.get() ? labelW + 5f : 0f) + valueW;
        h = HudStyle.PAD_Y * 2f + HudStyle.ROW_H;
    }

    /** Draws the text of this row with its value column starting at {@code valueX}. */
    public void drawText(GuiGraphicsExtractor ctx, Minecraft mc, boolean editor, float x, float valueX, float cy, float alpha) {
        if (showLabel.get()) {
            HudStyle.text(ctx, Msdf.Face.MEDIUM, label(mc, editor), x, cy, HudStyle.a(HudStyle.MUTED, alpha), HudStyle.ROW_EM);
        }
        HudStyle.text(ctx, Msdf.Face.MEDIUM, value(mc, editor), showLabel.get() ? valueX : x, cy,
                HudStyle.a(HudStyle.INK, alpha), HudStyle.ROW_EM);
    }

    @Override
    public void draw(GuiGraphicsExtractor ctx, float x, float y, float alpha, float dt, boolean editor) {
        Minecraft mc = Minecraft.getInstance();
        float a = alpha * appear;
        HudStyle.panel(ctx, x, y, w, h, a);
        float cy = y + h / 2f;
        drawText(ctx, mc, editor, x + HudStyle.PAD_X, x + HudStyle.PAD_X + labelW + 5f, cy, a);
    }
}
