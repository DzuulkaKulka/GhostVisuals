package com.ghostvisuals.client.module.modules.visuals;

import org.joml.Vector3f;

import java.util.function.IntUnaryOperator;

/** Bigger pieces made of {@link WorldFx} shapes, shared by the hats and the hit animations. */
final class FxShapes {
    /** A lit piece with a colour of its own: a = how much it covers, b = the gleam, c = light. */
    static final int SOLID = 8;

    private FxShapes() {}

    /**
     * A closed surface given as rows of points running around it. The side turned away from the camera goes first, so
     * the near one lies over it without sorting.
     *
     * @param rgb the colour of a column or, with {@code byRow}, of a row
     */
    static void shell(WorldFx fx, Vector3f[][] grid, float cover, boolean byRow, IntUnaryOperator rgb) {
        for (int side = 0; side < 2; side++) {
            for (int row = 0; row < grid.length - 1; row++) {
                for (int i = 0; i < grid[row].length - 1; i++) {
                    Vector3f a = grid[row][i], b = grid[row][i + 1], c = grid[row + 1][i + 1], d = grid[row + 1][i];
                    Vector3f normal = new Vector3f(c).sub(a).cross(new Vector3f(b).sub(d));
                    if (normal.lengthSquared() < 1e-12f) continue;
                    normal.normalize();
                    boolean near = normal.dot(fx.at.x + a.x, fx.at.y + a.y, fx.at.z + a.z) < 0;
                    if (near != (side == 1)) continue;
                    if (!near) normal.negate();
                    fx.shape(SOLID, cover, 0, light(normal) * (near ? 1 : 0.7f));
                    int tint = rgb.applyAsInt(byRow ? row : i);
                    fx.vertex(a, 0, 0, 1, tint);
                    fx.vertex(b, 1, 0, 1, tint);
                    fx.vertex(c, 1, 1, 1, tint);
                    fx.vertex(d, 0, 1, 1, tint);
                }
            }
        }
    }

    /** Light from above and a little from one side. */
    static float light(Vector3f normal) {
        return Math.max(0, Math.min(1, 0.52f + 0.42f * normal.y + 0.14f * normal.x + 0.08f * normal.z));
    }

    static void ball(WorldFx fx, Vector3f at, float radius, int rows, int around, float cover, IntUnaryOperator rowColor) {
        Vector3f[][] grid = new Vector3f[rows + 1][around + 1];
        for (int r = 0; r <= rows; r++) {
            float down = (float) Math.PI * r / rows, y = (float) Math.cos(down) * radius, wide = (float) Math.sin(down) * radius;
            for (int i = 0; i <= around; i++) {
                float a = WorldFx.TAU * (i % around) / around;
                grid[r][i] = new Vector3f(at.x + (float) Math.cos(a) * wide, at.y + y, at.z + (float) Math.sin(a) * wide);
            }
        }
        shell(fx, grid, cover, true, rowColor);
    }

    /** A thick five pointed star; {@code x} and {@code y} are the directions of its face. */
    static void star(WorldFx fx, Vector3f at, Vector3f x, Vector3f y, float size, float alpha, int rgb) {
        Vector3f n = new Vector3f(x).cross(y).normalize();
        Vector3f eye = new Vector3f(fx.at).add(at).negate();
        boolean front = n.dot(eye) > 0;
        if (!front) n.negate();
        Vector3f middle = new Vector3f(n).mul(size * 0.3f).add(at);
        Vector3f[] edge = new Vector3f[11];
        for (int i = 0; i <= 10; i++) {
            float a = WorldFx.TAU * i / 10 + (float) Math.PI / 2, r = i % 2 == 0 ? size : size * 0.44f;
            edge[i] = new Vector3f(at).add(new Vector3f(x).mul((float) Math.cos(a) * r)).add(new Vector3f(y).mul((float) Math.sin(a) * r));
        }
        fx.ball(at, size * 2.1f, 0, alpha * 0.55f, rgb);
        for (int i = 0; i < 10; i++) {
            // the two halves of every ray catch the light differently
            fx.shape(SOLID, 1, 0, i % 2 == 0 ? 0.95f : 0.5f);
            fx.vertex(middle, 0, 1, alpha, rgb);
            fx.vertex(edge[i], 0, 0, alpha, rgb);
            fx.vertex(edge[i + 1], 1, 0, alpha, rgb);
            fx.vertex(middle, 0, 1, alpha, rgb);
        }
    }

    /** A line of light from {@code from} to {@code to}, thickest at {@code to}. */
    static void streak(WorldFx fx, Vector3f from, Vector3f to, float half, float alpha, int rgb) {
        Vector3f[] p = {from, new Vector3f(from).lerp(to, 0.5f), to};
        fx.ribbon(p, new float[]{half * 0.1f, half * 0.7f, half}, new float[]{0, alpha * 0.7f, alpha}, new int[]{rgb, rgb, rgb}, 0.28f, 0.7f);
    }

    /** A band of one thickness and strength. */
    static void line(WorldFx fx, Vector3f[] p, float half, float alpha, float core, float hot, IntUnaryOperator rgb) {
        float[] w = new float[p.length], o = new float[p.length];
        int[] c = new int[p.length];
        for (int i = 0; i < p.length; i++) {
            w[i] = half;
            o[i] = alpha;
            c[i] = rgb.applyAsInt(i);
        }
        fx.ribbon(p, w, o, c, core, hot);
    }

    /** A crooked line of lightning; a new {@code seed} gives a new shape. */
    static Vector3f[] bolt(Vector3f from, Vector3f to, int points, float loose, int seed) {
        Vector3f[] p = new Vector3f[points];
        for (int i = 0; i < points; i++) {
            float along = i / (points - 1f), free = i == 0 || i == points - 1 ? 0 : loose;
            p[i] = new Vector3f(from).lerp(to, along).add((WorldFx.hash(seed + i * 3) - 0.5f) * free,
                    (WorldFx.hash(seed + i * 3 + 1) - 0.5f) * free * 0.5f, (WorldFx.hash(seed + i * 3 + 2) - 0.5f) * free);
        }
        return p;
    }
}
