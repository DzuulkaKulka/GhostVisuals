package com.ghostvisuals.client.module.modules.visuals;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Vector3f;

import java.util.Random;

/** Stars that light up one after another while thin lines grow between them, as on a map of the sky. */
final class Constellation {
    /** Stars as x (right), y (up) and brightness; lines as pairs of stars. The first star is where it begins. */
    private record Shape(float[][] stars, int[][] lines) {}

    private static final Shape GEMINI = new Shape(new float[][]{
            {-.28f, .92f, 1}, {-.34f, .55f, .5f}, {-.42f, .12f, .6f}, {-.55f, -.35f, .45f}, {-.72f, -.6f, .85f}, {-.95f, -.68f, .4f}, {-.68f, .64f, .35f},
            {.2f, .86f, 1}, {.12f, .5f, .45f}, {.15f, .18f, .65f}, {.02f, -.22f, .5f}, {-.08f, -.72f, .9f}, {.46f, .52f, .4f}, {.42f, -.14f, .4f}, {.4f, -.62f, .6f}, {-.3f, -.5f, .35f}},
            new int[][]{{0, 1}, {1, 2}, {2, 3}, {3, 4}, {4, 5}, {1, 6}, {1, 8}, {8, 7}, {8, 12}, {8, 9}, {9, 10}, {10, 11}, {9, 13}, {13, 14}, {3, 15}});
    private static final Shape DIPPER = new Shape(new float[][]{
            {-1, .3f, .85f}, {-.56f, .42f, .9f}, {-.25f, .22f, .7f}, {.06f, 0, .55f}, {.14f, -.42f, .75f}, {.74f, -.44f, .8f}, {.86f, .06f, 1}},
            new int[][]{{0, 1}, {1, 2}, {2, 3}, {3, 4}, {4, 5}, {5, 6}, {6, 3}});
    private static final Shape CASSIOPEIA = new Shape(new float[][]{
            {-.92f, .28f, .6f}, {-.46f, -.16f, .7f}, {0, .2f, 1}, {.36f, -.32f, .85f}, {.92f, .16f, .9f}},
            new int[][]{{0, 1}, {1, 2}, {2, 3}, {3, 4}});
    private static final Shape ORION = new Shape(new float[][]{
            {-.42f, .5f, 1}, {.3f, .46f, .75f}, {-.13f, -.02f, .65f}, {.02f, -.06f, .7f}, {.17f, -.11f, .65f}, {-.32f, -.78f, .7f}, {.42f, -.74f, 1}, {-.06f, .74f, .45f},
            {-.6f, .82f, .4f}, {-.44f, 1, .35f}, {.72f, .68f, .4f}, {.78f, .4f, .45f}, {.7f, .1f, .35f}},
            new int[][]{{0, 7}, {7, 1}, {0, 2}, {1, 4}, {2, 3}, {3, 4}, {2, 5}, {4, 6}, {0, 8}, {8, 9}, {1, 11}, {11, 10}, {11, 12}});
    private static final Shape CYGNUS = new Shape(new float[][]{
            {-.26f, .9f, 1}, {-.02f, .34f, .8f}, {.18f, -.2f, .4f}, {.42f, -.86f, .75f}, {-.46f, .02f, .6f}, {-.9f, -.14f, .45f}, {.4f, .62f, .6f}, {.8f, .72f, .45f}},
            new int[][]{{0, 1}, {1, 2}, {2, 3}, {1, 4}, {4, 5}, {1, 6}, {6, 7}});
    private static final Shape LEO = new Shape(new float[][]{
            {.56f, -.34f, 1}, {.6f, .02f, .4f}, {.4f, .22f, .8f}, {.46f, .52f, .4f}, {.7f, .7f, .5f}, {.88f, .5f, .4f}, {-.46f, .2f, .7f}, {-.96f, -.1f, .9f}, {-.44f, -.14f, .6f}},
            new int[][]{{0, 1}, {1, 2}, {2, 3}, {3, 4}, {4, 5}, {2, 6}, {6, 7}, {7, 8}, {8, 0}, {6, 8}});
    private static final Shape LYRA = new Shape(new float[][]{
            {-.02f, .85f, 1}, {.34f, .66f, .45f}, {.12f, .4f, .5f}, {-.24f, .28f, .5f}, {-.1f, -.7f, .7f}, {.28f, -.58f, .75f}},
            new int[][]{{0, 1}, {0, 2}, {1, 2}, {2, 3}, {3, 4}, {4, 5}, {5, 2}});
    private static final Shape[] BIG = {GEMINI, DIPPER, CASSIOPEIA, ORION, CYGNUS, LEO, LYRA}, SMALL = {DIPPER, CASSIOPEIA, LYRA, CYGNUS};

    private final Shape shape;
    private final Vector3f[] stars;
    /** When each star lights up, 0 the first and 1 the last. */
    private final float[] lit;
    private final float whole, unit, seed;
    private final boolean small;

    /** @param toEye from its place to the player who will see it from the front */
    Constellation(boolean small, float size, Vector3f toEye, Random rnd) {
        this.small = small;
        shape = small ? SMALL[rnd.nextInt(SMALL.length)] : BIG[rnd.nextInt(BIG.length)];
        unit = size;
        seed = rnd.nextFloat() * 100;
        Vector3f face = toEye.lengthSquared() < 1e-6f ? new Vector3f(0, 0, 1) : new Vector3f(toEye).normalize();
        Vector3f right = new Vector3f(0, 1, 0).cross(face);
        if (right.lengthSquared() < 1e-4f) right.set(1, 0, 0);
        right.normalize();
        Vector3f up = new Vector3f(face).cross(right);
        float turn = (rnd.nextFloat() - .5f) * 1.1f, c = (float) Math.cos(turn), s = (float) Math.sin(turn);
        int n = shape.stars.length;
        stars = new Vector3f[n];
        for (int i = 0; i < n; i++) {
            float x = shape.stars[i][0] * c - shape.stars[i][1] * s, y = shape.stars[i][0] * s + shape.stars[i][1] * c;
            stars[i] = new Vector3f(right).mul(x * size).add(up.x * y * size, up.y * y * size, up.z * y * size)
                    .add(new Vector3f(face).mul((rnd.nextFloat() - .5f) * .35f * size));
        }
        // the light runs along the lines, always at the same speed
        lit = new float[n];
        java.util.Arrays.fill(lit, 1e9f);
        lit[0] = 0;
        for (int round = 0; round < n; round++) {
            for (int[] line : shape.lines) {
                float far = stars[line[0]].distance(stars[line[1]]);
                lit[line[1]] = Math.min(lit[line[1]], lit[line[0]] + far);
                lit[line[0]] = Math.min(lit[line[0]], lit[line[1]] + far);
            }
        }
        float last = 0;
        for (float t : lit) last = Math.max(last, t);
        whole = last;
        for (int i = 0; i < n; i++) lit[i] /= whole;
    }

    /**
     * @param at   its middle, seen from the camera
     * @param done how much of it is drawn, from 0 to 1 and a bit further, so that the last star lights up too
     */
    void draw(VertexConsumer vc, PoseStack.Pose m, Vector3f at, float age, float done, float fade, int rgb, boolean ink) {
        Vector3f[] p = new Vector3f[stars.length];
        for (int i = 0; i < p.length; i++) p[i] = new Vector3f(stars[i]).add(at);
        float thin = small ? unit * .016f : .012f + unit * .003f, star = small ? unit * .15f : .06f + unit * .03f;
        int pale = WorldDraw.mix(rgb, 0xFFFFFF, .55f), white = WorldDraw.mix(rgb, 0xFFFFFF, .88f);
        for (int[] line : shape.lines) {
            int a = lit[line[0]] <= lit[line[1]] ? line[0] : line[1], b = a == line[0] ? line[1] : line[0];
            float grown = Math.min(1, (done - lit[a]) * whole / p[a].distance(p[b]));
            if (grown <= 0) continue;
            Vector3f end = new Vector3f(p[a]).lerp(p[b], grown);
            float breath = .85f + .15f * (float) Math.sin(age * .06f + seed + a);
            if (ink) {
                glow(vc, m, p[a], end, thin * 3f, WorldDraw.argb(fade * .6f, rgb));
                continue;
            }
            glow(vc, m, p[a], end, thin * 7f, WorldDraw.argb(fade * .34f * breath, rgb));
            glow(vc, m, p[a], end, thin * 1.6f, WorldDraw.argb(fade * .8f * breath, pale));
            if (grown < 1) WorldDraw.sprite(vc, m, end, star * .8f, WorldDraw.argb(fade * .9f, white));
        }
        for (int i = 0; i < p.length; i++) {
            float since = (done - lit[i]) * (small ? 4 : 7);
            if (since <= 0) continue;
            float bright = shape.stars[i][2], pop = Math.min(1, since), flash = Math.max(0, 1 - Math.abs(since - .8f));
            float twinkle = .82f + .18f * (float) Math.sin(age * (.13f + .05f * (i % 4)) + seed + i * 2.1f);
            float half = star * (.55f + bright * .85f) * pop * (1 + .5f * flash), light = fade * pop;
            if (ink) {
                WorldDraw.sprite(vc, m, p[i], half * 1.8f, WorldDraw.argb(light * .75f, rgb));
                continue;
            }
            WorldDraw.sprite(vc, m, p[i], half * 3.4f, WorldDraw.argb(light * (.28f + .22f * bright) * twinkle, rgb));
            WorldDraw.sprite(vc, m, p[i], half, WorldDraw.argb(light, white));
            WorldDraw.sprite(vc, m, p[i], half * .6f, WorldDraw.argb(light, 0xFFFFFF));
            if (bright > .68f) {
                float ray = half * (2.2f + 2.6f * bright) * twinkle;
                WorldDraw.sprite(vc, m, p[i], ray, half * .17f, WorldDraw.argb(light * .9f, white));
                WorldDraw.sprite(vc, m, p[i], half * .17f, ray, WorldDraw.argb(light * .9f, white));
            }
        }
    }

    /** A soft line that always turns its flat side to the camera. */
    private static void glow(VertexConsumer vc, PoseStack.Pose m, Vector3f a, Vector3f b, float half, int color) {
        Vector3f side = new Vector3f(b).sub(a).cross(a);
        if (side.lengthSquared() < 1e-12f) return;
        side.normalize(half);
        WorldDraw.vertex(vc, m, new Vector3f(a).add(side), 0, .5f, color);
        WorldDraw.vertex(vc, m, new Vector3f(a).sub(side), 1, .5f, color);
        WorldDraw.vertex(vc, m, new Vector3f(b).sub(side), 1, .5f, color);
        WorldDraw.vertex(vc, m, new Vector3f(b).add(side), 0, .5f, color);
    }
}
