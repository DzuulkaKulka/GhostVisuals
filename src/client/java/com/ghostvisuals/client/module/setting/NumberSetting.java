package com.ghostvisuals.client.module.setting;

import com.ghostvisuals.client.Lang;

public final class NumberSetting extends Setting {
    private final float min;
    private final float max;
    private final float step;
    private final String suffix;
    private float value;
    /** 0 = the setting's own unit, 1 = 0 to 100% of the slider, 2 = -100 to 100% with nothing in the middle. */
    private int percent;
    /** The value shown as 50%, for settings that have a normal in between; NaN when they do not. */
    private float normal = Float.NaN;

    public NumberSetting(String name, float defaultValue, float min, float max, float step) {
        this(name, defaultValue, min, max, step, "");
    }

    public NumberSetting(String name, float defaultValue, float min, float max, float step, String suffix) {
        super(name);
        this.min = min;
        this.max = max;
        this.step = step;
        this.suffix = suffix;
        set(defaultValue);
    }

    /** Shows the slider as 0 to 100%. Only the way it looks and drags: the stored value keeps its scale. */
    public NumberSetting asPercent() {
        percent = 1;
        return this;
    }

    /** Like {@link #asPercent()}, with this value exactly in the middle (50%). */
    public NumberSetting asPercent(float middle) {
        // A middle on the edge would leave half of the slider dead.
        normal = middle > min && middle < max ? middle : Float.NaN;
        return asPercent();
    }

    /** For a range around zero: -100% to 100%. */
    public NumberSetting asSignedPercent() {
        percent = 2;
        return this;
    }

    public float minValue() {
        return min;
    }

    public float maxValue() {
        return max;
    }

    /** One step up (1) or down (-1), as the arrows and the wheel do it. */
    public void nudge(int direction) {
        if (percent != 0) setPercent(percent() + direction * (percent == 2 ? .005f : .01f));
        else set(value + direction * (step > 0f ? step : (max - min) / 10f));
    }

    public float get() {
        return value;
    }

    public void set(float raw) {
        if (!Float.isFinite(raw)) return;
        float clamped = Math.max(min, Math.min(max, raw));
        if (step > 0f && percent == 0) {
            clamped = min + Math.round((clamped - min) / step) * step;
        }
        this.value = Math.max(min, Math.min(max, clamped));
    }

    public float percent() {
        if (max - min <= 0f) return 0f;
        if (Float.isNaN(normal)) return (value - min) / (max - min);
        return value <= normal ? .5f * (value - min) / (normal - min) : .5f + .5f * (value - normal) / (max - normal);
    }

    public void setPercent(float to) {
        if (!Float.isFinite(to)) return;
        float t = Math.max(0f, Math.min(1f, to));
        if (percent != 0) {
            float parts = percent == 2 ? 200f : 100f;
            t = Math.round(t * parts) / parts;
        }
        if (Float.isNaN(normal)) set(min + (max - min) * t);
        else set(t <= .5f ? min + (normal - min) * t * 2f : normal + (max - normal) * (t * 2f - 1f));
    }

    public String display() {
        if (percent == 1) return Math.round(percent() * 100f) + "%";
        if (percent == 2) return Math.round(percent() * 200f - 100f) + "%";
        if (step >= 1f) {
            return (int) value + Lang.t(suffix);
        }
        return String.format(java.util.Locale.ROOT, step < 0.1f ? "%.2f" : "%.1f", value) + Lang.t(suffix);
    }
}
