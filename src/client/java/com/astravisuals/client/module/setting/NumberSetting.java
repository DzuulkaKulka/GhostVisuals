package com.astravisuals.client.module.setting;

public final class NumberSetting extends Setting {
    private final float min;
    private final float max;
    private final float step;
    private final String suffix;
    private float value;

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

    public float minValue() {
        return min;
    }

    public float maxValue() {
        return max;
    }

    public float stepValue() {
        return step > 0f ? step : (max - min) / 10f;
    }

    public float get() {
        return value;
    }

    public void set(float raw) {
        if (!Float.isFinite(raw)) return;
        float clamped = Math.max(min, Math.min(max, raw));
        if (step > 0f) {
            clamped = min + Math.round((clamped - min) / step) * step;
        }
        this.value = Math.max(min, Math.min(max, clamped));
    }

    public float percent() {
        return max - min <= 0f ? 0f : (value - min) / (max - min);
    }

    public void setPercent(float percent) {
        set(min + (max - min) * Math.max(0f, Math.min(1f, percent)));
    }

    public String display() {
        if (step >= 1f) {
            return (int) value + suffix;
        }
        return String.format(step < 0.1f ? "%.2f" : "%.1f", value) + suffix;
    }
}
