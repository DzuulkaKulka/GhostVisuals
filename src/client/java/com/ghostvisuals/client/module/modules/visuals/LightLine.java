package com.ghostvisuals.client.module.modules.visuals;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;

import java.util.Random;

/** A streak of light that flies through the air on a gentle curve: bright at the front, melting away behind. */
final class LightLine {
    private static final float STEP = .1f;
    private static final int PIECES = 14;

    /** Its whole way, drawn up when it appears; later only a piece of it is on show, further and further along. */
    private final float[] way;
    private final int points;
    private final float body, half, speed, drag;

    /**
     * @param size  size of a usual particle at the same place
     * @param speed blocks a tick at the start
     * @param drag  what is left of the speed after a tick
     */
    LightLine(float size, Vector3f heading, float speed, float drag, int life, Random rnd) {
        this.speed = speed;
        this.drag = drag;
        body = size * (5.5f + rnd.nextFloat() * 3.5f);
        half = size * .1f;
        points = (int) Math.ceil(travelled(life) / STEP) + 2;
        way = new float[points * 3];
        double yaw = Math.atan2(heading.z, heading.x), pitch = Math.asin(Math.max(-1, Math.min(1, heading.y)));
        double bend = (rnd.nextDouble() - .5) * .5, sway = .25 + rnd.nextDouble() * .3, start = rnd.nextDouble() * 6.28, lift = rnd.nextDouble() * 6.28;
        float x = 0, y = 0, z = 0;
        for (int i = 1; i < points; i++) {
            double s = i * STEP;
            double a = yaw + bend * s + sway * (Math.sin(s * .9 + start) - Math.sin(start));
            double b = pitch * Math.exp(-s * .12) + .2 * (Math.sin(s * .8 + lift) - Math.sin(lift));
            way[i * 3] = x += (float) (Math.cos(a) * Math.cos(b)) * STEP;
            way[i * 3 + 1] = y += (float) Math.sin(b) * STEP;
            way[i * 3 + 2] = z += (float) (Math.sin(a) * Math.cos(b)) * STEP;
        }
    }

    private float travelled(float age) {
        return drag >= 1 ? speed * age : speed * (1 - (float) Math.pow(drag, age)) / (1 - drag);
    }

    private Vector3f point(float along, Vector3f from) {
        float at = along / STEP;
        int i = Math.max(0, Math.min(points - 2, (int) at)), k = i * 3;
        float t = Math.max(0, Math.min(1, at - i));
        return new Vector3f(way[k] + (way[k + 3] - way[k]) * t, way[k + 1] + (way[k + 4] - way[k + 1]) * t,
                way[k + 2] + (way[k + 5] - way[k + 2]) * t).add(from);
    }

    /** @param from where it started, seen from the camera */
    void draw(VertexConsumer vc, PoseStack.Pose m, Vector3f from, float age, float fade, int rgb, boolean ink) {
        float head = travelled(age), tail = Math.max(0, head - body);
        if (head - tail < .02f) return;
        Vector3f[] p = new Vector3f[PIECES + 1], side = new Vector3f[PIECES + 1];
        for (int i = 0; i <= PIECES; i++) p[i] = point(tail + (head - tail) * i / PIECES, from);
        for (int i = 0; i <= PIECES; i++) {
            side[i] = new Vector3f(p[Math.min(PIECES, i + 1)]).sub(p[Math.max(0, i - 1)]).cross(p[i]);
            if (side[i].lengthSquared() > 1e-10f) side[i].normalize();
        }
        if (ink) {
            strip(vc, m, p, side, half * 3.2f, fade * .75f, rgb);
            WorldDraw.sprite(vc, m, p[PIECES], half * 4f, WorldDraw.argb(fade * near(p[PIECES]) * .7f, rgb));
            return;
        }
        strip(vc, m, p, side, half * 6.5f, fade * .5f, rgb);
        strip(vc, m, p, side, half * 2.4f, fade * .85f, WorldDraw.mix(rgb, 0xFFFFFF, .15f));
        strip(vc, m, p, side, half, fade, WorldDraw.mix(rgb, 0xFFFFFF, .78f));
        float near = near(p[PIECES]);
        WorldDraw.sprite(vc, m, p[PIECES], half * 7f, WorldDraw.argb(fade * near * .6f, rgb));
        WorldDraw.sprite(vc, m, p[PIECES], half * 2.6f, WorldDraw.argb(fade * near, WorldDraw.mix(rgb, 0xFFFFFF, .85f)));
    }

    /** Right in front of your eyes it would cover half the screen. */
    private static float near(Vector3f p) {
        return Math.max(0, Math.min(1, (p.length() - 1.5f) / 2.2f));
    }

    private static void strip(VertexConsumer vc, PoseStack.Pose m, Vector3f[] p, Vector3f[] side, float half, float alpha, int rgb) {
        Vector3f left = null, right = null;
        int before = 0;
        for (int i = 0; i < p.length; i++) {
            float u = i / (float) (p.length - 1), wide = half * (.25f + .75f * u);
            Vector3f l = new Vector3f(side[i]).mul(wide).add(p[i]), r = new Vector3f(side[i]).mul(-wide).add(p[i]);
            int ink = WorldDraw.argb(alpha * near(p[i]) * u * (.4f + .6f * u), rgb);
            if (left != null) {
                WorldDraw.vertex(vc, m, left, 0, .5f, before);
                WorldDraw.vertex(vc, m, right, 1, .5f, before);
                WorldDraw.vertex(vc, m, r, 1, .5f, ink);
                WorldDraw.vertex(vc, m, l, 0, .5f, ink);
            }
            left = l;
            right = r;
            before = ink;
        }
    }
}
