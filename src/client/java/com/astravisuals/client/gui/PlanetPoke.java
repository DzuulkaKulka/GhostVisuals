package com.astravisuals.client.gui;

/**
 * The planet behind the main menu can be pushed about: a click knocks it away from the pointer, holding it
 * drags it against a spring, and it wobbles back into place. All lengths are in gui pixels.
 */
final class PlanetPoke {

    private float x, y, vx, vy;
    private float squash, squashSpeed;
    private float spin, spinSpeed;
    private boolean held;
    private double grabX, grabY;
    private double lastX = Double.NaN, lastY;
    private boolean wasOver;

    /** Centre and radius of the planet as the shader draws it. */
    private static float centreX(int width) {
        return width * .70f;
    }

    private static float centreY(int height) {
        return height * .40f;
    }

    private static float radius(int height) {
        return height * .155f;
    }

    boolean over(double mx, double my, int width, int height) {
        double dx = mx - centreX(width) - x, dy = my - centreY(height) - y;
        return Math.hypot(dx, dy) <= radius(height);
    }

    /** A press on the planet: an immediate knock, and a grip for dragging until release. */
    void press(double mx, double my, int width, int height) {
        float r = radius(height);
        double dx = centreX(width) + x - mx, dy = centreY(height) + y - my;
        double length = Math.max(1, Math.hypot(dx, dy));
        vx += (float) (dx / length) * r * 4.2f;
        vy += (float) (dy / length) * r * 4.2f;
        // a knock off centre sets it turning
        spinSpeed += (float) (dx / r) * 3.2f + (dx >= 0 ? .8f : -.8f);
        squashSpeed += 4.6f;
        held = true;
        grabX = mx - x;
        grabY = my - y;
    }

    void release() {
        held = false;
    }

    void update(double mx, double my, int width, int height, float dt) {
        float r = radius(height);
        boolean over = over(mx, my, width, height);
        // brushing past quickly nudges it too
        if (!held && over && !wasOver && !Double.isNaN(lastX) && dt > 0) {
            float sx = (float) Math.clamp((mx - lastX) / dt, -900, 900);
            float sy = (float) Math.clamp((my - lastY) / dt, -900, 900);
            vx += sx * .16f;
            vy += sy * .16f;
            spinSpeed += sx / 260f;
            squashSpeed += Math.min(2.2f, (float) Math.hypot(sx, sy) / 320f);
        }
        wasOver = over;
        lastX = mx;
        lastY = my;

        // small steps keep the spring steady when a frame is long
        for (float left = dt; left > 0; left -= 1f / 120f) {
            float step = Math.min(left, 1f / 120f);
            float stretch = 0f;
            if (held) {
                double dx = mx - grabX, dy = my - grabY;
                double reach = r * 1.25, length = Math.hypot(dx, dy);
                double give = 1.0 / (1.0 + length / reach);
                float tx = (float) (dx * give), ty = (float) (dy * give);
                vx += ((tx - x) * 210f - vx * 17f) * step;
                vy += ((ty - y) * 210f - vy * 17f) * step;
                stretch = (float) Math.min(.3, Math.hypot(x, y) / r * .3);
            } else {
                vx += (-x * 62f - vx * 3.6f) * step;
                vy += (-y * 62f - vy * 3.6f) * step;
            }
            x += vx * step;
            y += vy * step;
            squashSpeed += ((stretch - squash) * 190f - squashSpeed * 8f) * step;
            squash += squashSpeed * step;
            spin += spinSpeed * step;
            spinSpeed *= (float) Math.exp(-step * 1.1f);
        }
    }

    /** Offset to the right, as a share of half the screen height (the shader's unit). */
    float shiftX(int height) {
        return x * 2f / height;
    }

    /** Offset upwards, in the same unit. */
    float shiftY(int height) {
        return -y * 2f / height;
    }

    float squash() {
        return Math.clamp(squash, -.35f, .35f);
    }

    /** Turn of the surface, in radians. */
    float spin() {
        return spin;
    }
}
