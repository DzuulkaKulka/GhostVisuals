package com.ghostvisuals.client.hud;

import com.ghostvisuals.client.module.setting.BooleanSetting;
import com.ghostvisuals.client.module.setting.NumberSetting;
import com.ghostvisuals.client.module.setting.ModeSetting;
import com.ghostvisuals.client.module.setting.Setting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/**
 * One piece of the HUD. Its position is stored relative to a screen anchor so it survives
 * resolution and GUI-scale changes. {@code dx/dy} is the smoothed on-screen top-left.
 */
public abstract class HudElement {

    public enum H { LEFT, CENTER, RIGHT }

    public enum V { TOP, CENTER, BOTTOM }

    public final String id;
    public final String name;
    public final BooleanSetting visible;

    public H ha;
    public V va;
    public float ox;
    public float oy;
    /** id of the panel this element is merged into, or null. */
    public String dock;

    public final H defH;
    public final V defV;
    public final float defOx;
    public final float defOy;
    public final String defDock;

    /** Per-element options shown in the editor menu and saved with the layout. */
    public final List<Setting> options = new ArrayList<>();

    /** Puts every option back to the value it was created with. */
    private final List<Runnable> optionDefaults = new ArrayList<>();

    protected <S extends Setting> S option(S setting) {
        options.add(setting);
        if (setting instanceof BooleanSetting b) {
            boolean value = b.get();
            optionDefaults.add(() -> b.set(value));
        } else if (setting instanceof NumberSetting n) {
            float value = n.get();
            optionDefaults.add(() -> n.set(value));
        } else if (setting instanceof ModeSetting m) {
            int value = m.getIndex();
            optionDefaults.add(() -> m.setIndex(value));
        }
        return setting;
    }

    /** User scale (applied around the top-left corner). */
    public float scale = 1f;
    /** Scale used by reset (some elements are smaller by default). */
    protected float defScale = 1f;

    /** Last measured size (GUI-scaled pixels). */
    public float w;
    public float h;
    /** Smoothed on-screen position. */
    public float dx;
    public float dy;
    public boolean placed;
    /** Fade/scale-in progress after being detached. */
    public float appear = 1f;

    protected HudElement(String id, String name, BooleanSetting visible,
                         H ha, V va, float ox, float oy, String dock) {
        this.id = id;
        this.name = name;
        this.visible = visible;
        this.ha = this.defH = ha;
        this.va = this.defV = va;
        this.ox = this.defOx = ox;
        this.oy = this.defOy = oy;
        this.dock = this.defDock = dock;
    }

    /** Extra scale applied per frame (e.g. the target panel shrinking with distance); not saved. */
    protected float runtimeScale = 1f;

    public float drawScale() {
        return scale * runtimeScale;
    }

    public float sw() {
        return w * drawScale();
    }

    public float sh() {
        return h * drawScale();
    }

    public boolean isShown() {
        return visible == null || visible.get();
    }

    public boolean dockable() {
        return false;
    }

    public float anchorX(int sw) {
        return switch (ha) {
            case LEFT -> ox;
            case CENTER -> (sw - sw()) / 2f + ox;
            case RIGHT -> sw - sw() - ox;
        };
    }

    public float anchorY(int sh) {
        return switch (va) {
            case TOP -> oy;
            case CENTER -> (sh - sh()) / 2f + oy;
            case BOTTOM -> sh - sh() - oy;
        };
    }

    /** Re-derives anchor and offsets from an absolute on-screen position. */
    public void setFromPosition(float x, float y, int sw, int sh) {
        float cx = x + sw() / 2f;
        float cy = y + sh() / 2f;
        if (cx < sw / 3f) {
            ha = H.LEFT;
            ox = x;
        } else if (cx > sw * 2f / 3f) {
            ha = H.RIGHT;
            ox = sw - sw() - x;
        } else {
            ha = H.CENTER;
            ox = x - (sw - sw()) / 2f;
        }
        if (cy < sh / 3f) {
            va = V.TOP;
            oy = y;
        } else if (cy > sh * 2f / 3f) {
            va = V.BOTTOM;
            oy = sh - sh() - y;
        } else {
            va = V.CENTER;
            oy = y - (sh - sh()) / 2f;
        }
    }

    /** True when the element stands in for something the game draws; it is added where the game has it. */
    public boolean replacesGame() {
        return false;
    }

    /** Back to the default place; size and options stay. */
    public void goHome() {
        ha = defH;
        va = defV;
        ox = defOx;
        oy = defOy;
        dock = defDock;
    }

    /** On-screen top-left of the default place at the current size. */
    public float[] home(int sw, int sh) {
        H h0 = ha;
        V v0 = va;
        float x0 = ox, y0 = oy;
        String d0 = dock;
        goHome();
        float[] at = {anchorX(sw), anchorY(sh)};
        ha = h0;
        va = v0;
        ox = x0;
        oy = y0;
        dock = d0;
        return at;
    }

    /** Place, size and every option; only whether the element is shown stays as it is. */
    public void reset() {
        optionDefaults.forEach(Runnable::run);
        goHome();
        scale = defScale;
    }

    /** True when the element is glued to something in the world instead of the screen anchor. */
    public boolean followsWorld() {
        return false;
    }

    /** Screen top-left of a world-attached element, or null while it is off screen. */
    public float[] worldPosition(int sw, int sh) {
        return null;
    }

    /** Computes {@link #w} and {@link #h}. */
    public abstract void measure(Minecraft mc, boolean editor);

    public abstract void draw(GuiGraphicsExtractor ctx, float x, float y, float alpha, float dt, boolean editor);
}
