package com.ghostvisuals.client.module.modules.visuals;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.Random;
import java.util.function.IntUnaryOperator;

/**
 * A little squiggle that crawls through the air like a snake: its whole way is drawn up when it appears
 * and later only a piece of it is on show, further and further along.
 */
final class ParticleLine {
    static final int WAVY = 0, LOOPS = 1, COIL = 2, ZIGZAG = 3, MIXED = 4;

    /** The way it goes, from where it starts, and how far apart its points are counted along the middle. */
    private final float[] way;
    private final float step, body, half, speed, drag;
    private final int points;

    /**
     * @param size  size of a usual particle at the same place
     * @param speed blocks a tick at the start
     * @param drag  what is left of the speed after a tick
     */
    ParticleLine(int kind, float size, Vector3f heading, float speed, float drag, int life, Random rnd) {
        if (kind == MIXED) kind = rnd.nextInt(MIXED);
        this.speed = speed;
        this.drag = drag;
        body = size * (kind == ZIGZAG ? 2.9f : 3.4f);
        half = size * .058f;
        float wave = size * (kind == WAVY ? 1.3f : kind == LOOPS ? .82f : kind == COIL ? .62f : .74f), tall = size * (kind == WAVY ? .26f : kind == ZIGZAG ? .24f : .25f);
        step = kind == ZIGZAG ? wave / 2 : wave / 18;
        points = (int) Math.ceil((body + travelled(life)) / step) + 2;
        way = new float[points * 3];

        double yaw = Math.atan2(heading.z, heading.x), pitch = Math.asin(Math.max(-1, Math.min(1, heading.y)));
        double bend = (rnd.nextDouble() - .5) * 1.1, sway = rnd.nextDouble() * 6.28, tilt = (rnd.nextDouble() - .5) * 2.2, start = rnd.nextDouble() * 6.28;
        Vector3f middle = new Vector3f(), ahead = new Vector3f(), side = new Vector3f(), up = new Vector3f(), p = new Vector3f();
        for (int i = 0; i < points; i++) {
            double s = i * step, a = yaw + bend * s + .5 * Math.sin(s * 1.1 + sway) - .5 * Math.sin(sway), b = pitch * Math.exp(-s * .25) + .22 * Math.sin(s * 1.5 + start);
            ahead.set((float) (Math.cos(a) * Math.cos(b)), (float) Math.sin(b), (float) (Math.sin(a) * Math.cos(b)));
            if (i > 0) middle.add(ahead.x * step, ahead.y * step, ahead.z * step);
            side.set((float) -Math.sin(a), 0, (float) Math.cos(a)).rotateAxis((float) tilt, ahead.x, ahead.y, ahead.z);
            side.cross(ahead, up);
            double turn = s / wave * Math.PI * 2 + start;
            float sin = (float) Math.sin(turn), cos = (float) Math.cos(turn);
            p.set(middle);
            switch (kind) {
                case WAVY -> p.add(up.mul(sin * tall));
                case ZIGZAG -> p.add(up.mul(i % 2 == 0 ? tall : -tall));
                case LOOPS -> p.add(up.mul(-cos * tall)).add(ahead.mul(-sin * tall));
                default -> p.add(up.mul(sin * tall)).add(side.mul(cos * tall));
            }
            way[i * 3] = p.x;
            way[i * 3 + 1] = p.y;
            way[i * 3 + 2] = p.z;
        }
    }

    private float travelled(float age) {
        return drag >= 1 ? speed * age : speed * (1 - (float) Math.pow(drag, age)) / (1 - drag);
    }

    private Vector3f point(float at, Vector3f to) {
        int i = Math.max(0, Math.min(points - 2, (int) at));
        float t = Math.max(0, Math.min(1, at - i));
        int k = i * 3;
        return to.set(way[k] + (way[k + 3] - way[k]) * t, way[k + 1] + (way[k + 4] - way[k + 1]) * t, way[k + 2] + (way[k + 5] - way[k + 2]) * t);
    }

    /**
     * @param from  where it started, seen from the camera
     * @param color colour of a place on it, 0 at the tail and 255 at the head
     */
    void draw(VertexConsumer vc, PoseStack.Pose m, Vec3 from, float age, float fade, IntUnaryOperator color) {
        float tail = travelled(age) / step, head = tail + body / step;
        Vector3f a = point(tail, new Vector3f()), b = new Vector3f(), ahead = new Vector3f(), side = new Vector3f();
        float ox = (float) from.x, oy = (float) from.y, oz = (float) from.z;
        a.add(ox, oy, oz);
        Vector3f left = null, right = null;
        int before = 0;
        // the ends lie between two points, the rest is exactly on them, so the shape stands still while the line moves on
        for (float at = tail; ; ) {
            boolean end = at >= head;
            float next = Math.min(head, (float) Math.floor(at) + 1);
            if (next - at < .02f && !end) next = Math.min(head, next + 1);
            if (!end) point(next, b).add(ox, oy, oz);
            if (!end) {
                Vector3f now = new Vector3f(b).sub(a);
                if (now.lengthSquared() > 1e-10f) now.normalize();
                if (left == null) ahead.set(now);
                else ahead.add(now);   // in a corner: halfway between the two pieces
            }
            ahead.cross(a, side);
            if (side.lengthSquared() > 1e-10f) side.normalize();
            float u = (at - tail) / (head - tail), wide = half * (.12f + .88f * (float) Math.sqrt(Math.min(1, Math.min(u / .45f, (1 - u) / .12f))));
            side.mul(wide);
            // right in front of your eyes it would cover half the screen
            float near = Math.max(0, Math.min(1, (a.length() - 1.3f) / 1.4f));
            Vector3f l = new Vector3f(a).add(side), r = new Vector3f(a).sub(side);
            int ink = WorldDraw.argb(fade * near * Math.min(1, .25f + u * 2.4f), color.applyAsInt((int) (u * 255)));
            if (left != null) WorldDraw.quad(vc, m, left, right, r, l, before, ink);
            if (end) break;
            left = l;
            right = r;
            before = ink;
            ahead.set(b).sub(a);
            if (ahead.lengthSquared() > 1e-10f) ahead.normalize();
            a.set(b);
            at = next;
        }
    }
}
