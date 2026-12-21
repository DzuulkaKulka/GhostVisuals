package com.astravisuals.client.hud;

/** Critically-underdamped spring: gives the slight overshoot of iOS-style motion. */
public final class Spring {
    private float value;
    private float velocity;
    private float stiffness;
    private float damping;

    public Spring(float initial) {
        this(initial, 320f, 24f);
    }

    public Spring(float initial, float stiffness, float damping) {
        this.value = initial;
        this.stiffness = stiffness;
        this.damping = damping;
    }

    /** Apple-style tuning: {@code response} in seconds, {@code fraction} below 1 overshoots. */
    public void tune(float response, float fraction) {
        float omega = (float) (2 * Math.PI) / response;
        stiffness = omega * omega;
        damping = 2f * fraction * omega;
    }

    public float update(float target, float dt) {
        float step = Math.min(dt, 0.05f);
        int sub = 3;
        float h = step / sub;
        for (int i = 0; i < sub; i++) {
            float accel = stiffness * (target - value) - damping * velocity;
            velocity += accel * h;
            value += velocity * h;
        }
        return value;
    }

    public float get() {
        return value;
    }

    public void set(float v) {
        value = v;
        velocity = 0f;
    }
}
