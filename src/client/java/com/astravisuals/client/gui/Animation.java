package com.astravisuals.client.gui;

/**
 * Frame-rate independent smoothing.
 * <p>
 * {@code speed} is "how many times per second the remaining distance is halved-ish";
 * small values are slow, large values are snappy. Because it is exponential it looks
 * identical at 60 and 240 fps, unlike the old {@code value += (target - value) * k}.
 */
public class Animation {
    private float value;

    public Animation(float initial) {
        this.value = initial;
    }

    public float update(float target, float deltaSeconds, float speed) {
        float factor = 1f - (float) Math.exp(-speed * Math.max(0f, deltaSeconds));
        value += (target - value) * factor;
        if (Math.abs(target - value) < 0.0005f) {
            value = target;
        }
        return value;
    }

    /** Fixed-step fallback for callers without a delta (≈60 fps). */
    public float update(float target, float speed) {
        return update(target, 1f / 60f, speed);
    }

    public float get() {
        return value;
    }

    public void set(float value) {
        this.value = value;
    }

    public static float easeOutCubic(float t) {
        float inv = 1f - t;
        return 1f - inv * inv * inv;
    }

    public static float easeOutQuint(float t) {
        float inv = 1f - t;
        return 1f - inv * inv * inv * inv * inv;
    }

    public static float easeOutBack(float t) {
        float c1 = 1.70158f;
        float c3 = c1 + 1f;
        float inv = t - 1f;
        return 1f + c3 * inv * inv * inv + c1 * inv * inv;
    }
}
