package com.ghostvisuals.client.module.modules.visuals;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** What flashes on a target the moment you hit it. */
final class HitAnimations {
    static final String[] NAMES = {"None", "Recolor", "Slash", "Impact", "Shards", "Stars", "Lightning", "Magic circle", "Hearts"};
    static final int NONE = 0, RECOLOR = 1;
    private static final int SLASH = 2, IMPACT = 3, SHARDS = 4, STARS = 5, LIGHTNING = 6, CIRCLE = 7, HEARTS = 8;
    private static final int MOST = 12;
    /** Seconds every animation lasts. */
    private static final double[] LENGTH = {0, 0, 0.42, 0.42, 0.75, 0.8, 0.5, 0.7, 0.95};
    /** Two quick clicks on one target make one animation. */
    private static final double GAP = 0.16;

    private static final class Strike {
        final LivingEntity target;
        /** From the target's feet to the place that was hit. */
        final Vector3f place;
        final double start = WorldFx.seconds();
        final int seed = (int) System.nanoTime();
        final int kind, rgb, other;
        final boolean crit;
        final Vector3f right, up;
        Vec3 at;

        Strike(LivingEntity target, Vector3f place, int kind, int rgb, int other, boolean crit, Vector3f right, Vector3f up) {
            this.target = target;
            this.place = place;
            this.kind = kind;
            this.rgb = rgb;
            this.other = other;
            this.crit = crit;
            this.right = right;
            this.up = up;
            this.at = target.position();
        }

        float hash(int n) {
            return WorldFx.hash(seed + n * 31);
        }
    }

    private final List<Strike> strikes = new ArrayList<>();

    void clear() {
        strikes.clear();
    }

    void strike(LivingEntity target, int kind, int rgb, int other, boolean crit) {
        double now = WorldFx.seconds();
        for (Strike s : strikes) if (s.target == target && now - s.start >= 0 && now - s.start < GAP) return;
        if (strikes.size() >= MOST) strikes.remove(0);
        var camera = Minecraft.getInstance().gameRenderer.mainCamera();
        strikes.add(new Strike(target, place(target), kind, rgb, other, crit,
                new Vector3f(camera.leftVector()).negate(), new Vector3f(camera.upVector())));
    }

    /** Where the look meets the target, a little in front of it. */
    private static Vector3f place(LivingEntity target) {
        var player = Minecraft.getInstance().player;
        AABB box = target.getBoundingBox();
        Vec3 eye = player.getEyePosition(), look = player.getViewVector(1);
        Vec3 hit = box.contains(eye) ? null : box.clip(eye, eye.add(look.scale(8))).orElse(null);
        if (hit == null) {
            hit = new Vec3(Mth.clamp(eye.x, box.minX, box.maxX), Mth.lerp(0.62, box.minY, box.maxY), Mth.clamp(eye.z, box.minZ, box.maxZ));
        }
        Vec3 back = eye.subtract(hit);
        double far = back.length();
        if (far > 0.5) hit = hit.add(back.scale(Math.min(0.3, far * 0.2) / far));
        return new Vector3f((float) (hit.x - target.getX()), (float) (hit.y - target.getY()), (float) (hit.z - target.getZ()));
    }

    void render(LevelRenderContext ctx, float size) {
        if (strikes.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        double now = WorldFx.seconds();
        strikes.removeIf(s -> now < s.start || now - s.start >= LENGTH[s.kind] || s.target.level() != mc.level);
        if (strikes.isEmpty()) return;
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        List<Strike> shown = List.copyOf(strikes);
        List<Vector3f> feet = new ArrayList<>();
        for (Strike s : shown) {
            if (!s.target.isRemoved()) s.at = s.target.getPosition(partial);
            feet.add(WorldDraw.relative(s.at));
        }
        WorldFx.submitAbove(ctx, fx -> {
            for (int i = 0; i < shown.size(); i++) {
                Strike s = shown.get(i);
                float seconds = (float) (now - s.start), t = seconds / (float) LENGTH[s.kind];
                float big = size * (s.crit ? 1.22f : 1);
                fx.at.set(feet.get(i));
                float floor = 0.02f + fx.at.length() * 0.0016f;
                fx.at.add(s.place);
                fx.second(s.other);
                switch (s.kind) {
                    case SLASH -> {
                        slash(fx, s, t, big, false);
                        if (s.crit) slash(fx, s, Math.max(0, t * 1.25f - 0.25f), big, true);
                    }
                    case IMPACT -> impact(fx, s, t, big);
                    case SHARDS -> shards(fx, s, seconds, t, big);
                    case STARS -> stars(fx, s, seconds, t, big);
                    case LIGHTNING -> lightning(fx, s, seconds, t, big, floor - s.place.y);
                    case CIRCLE -> circle(fx, s, t, big);
                    case HEARTS -> hearts(fx, s, seconds, t, big);
                    default -> { }
                }
            }
        });
    }

    private static float out(float t) {
        t = Math.max(0, Math.min(1, t));
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    private static Vector3f plane(Strike s, float x, float y) {
        return new Vector3f(s.right).mul(x).add(s.up.x * y, s.up.y * y, s.up.z * y);
    }

    private static final Vector3f ZERO = new Vector3f();

    /** A blade of light cutting across: wide in the middle, sharp at both ends. */
    private static void slash(WorldFx fx, Strike s, float t, float size, boolean second) {
        if (t <= 0) return;
        float side = s.hash(1) < 0.5f == second ? 1 : -1;
        float tilt = side * (0.45f + 0.35f * s.hash(2));
        float cos = (float) Math.cos(tilt), sin = (float) Math.sin(tilt);
        Vector3f toward = new Vector3f(s.right).cross(s.up);
        int n = 30;
        float drawn = out(t / 0.42f), gone = out((t - 0.32f) / 0.68f);
        for (int layer = 0; layer < 2; layer++) {
            Vector3f[] p = new Vector3f[n];
            float[] w = new float[n], o = new float[n];
            int[] c = new int[n];
            for (int i = 0; i < n; i++) {
                float u = i / (n - 1f);
                float a = (float) Math.PI * (1.08f - 1.16f * Mth.lerp(u, gone * 0.75f, Math.max(drawn, 0.02f)));
                float x = side * (float) Math.cos(a) * 0.98f, y = (float) Math.sin(a) * 0.42f - 0.2f;
                p[i] = plane(s, (x * cos - y * sin) * size, (x * sin + y * cos) * size)
                        .add(toward.x * 0.2f * (float) Math.sin(a), toward.y * 0.2f * (float) Math.sin(a), toward.z * 0.2f * (float) Math.sin(a));
                float blade = (float) Math.pow(Math.sin(Math.PI * Math.min(1, 0.03f + u * 0.97f)), 0.8);
                w[i] = (layer == 0 ? 0.2f : 0.085f) * size * blade * (1 - 0.55f * gone) + 0.003f;
                o[i] = (0.35f + 0.65f * u) * (1 - gone * gone) * (layer == 0 ? 0.9f : 1);
                c[i] = layer == 0 ? WorldFx.mix(s.other, s.rgb, u) : WorldFx.mix(s.rgb, 0xFFFFFF, 0.55f);
            }
            fx.ribbon(p, w, o, c, layer == 0 ? 0.34f : 0.62f, layer == 0 ? 0.15f : 0.9f);
            if (layer == 0) {
                fx.second(s.other);
                for (int i = 0; i < 7; i++) {
                    float u = 0.15f + 0.8f * s.hash(20 + i);
                    if (u > drawn) continue;
                    Vector3f from = p[(int) (u * (n - 1))];
                    float fly = out(t) * (0.15f + 0.3f * s.hash(40 + i)) * size;
                    fx.ball(new Vector3f(from).add(plane(s, -sin * side * fly, cos * fly)), 0.045f * size * (1 - t), 1, 1 - t, s.rgb);
                }
            }
        }
        fx.star(ZERO, 0.42f * size * (1 - t), 0.7f * (1 - t), s.rgb);
    }

    /** A flash with streaks shooting out of it. */
    private static void impact(WorldFx fx, Strike s, float t, float size) {
        float fade = 1 - t, open = out(t);
        fx.shape(WorldFx.CIRCLE, 0.12f + 0.88f * open, 0, t).sprite(0, 0, 0, 0.85f * size, fade * fade, s.rgb);
        for (int i = 0; i < 16; i++) {
            float a = WorldFx.TAU * (i + 0.7f * s.hash(i)) / 16, far = (0.45f + 0.6f * s.hash(i + 30)) * size;
            float head = far * out(t * 1.25f), tail = far * out((t - 0.18f) * 1.15f);
            if (head - tail < 0.01f) continue;
            FxShapes.streak(fx, plane(s, (float) Math.cos(a) * tail, (float) Math.sin(a) * tail),
                    plane(s, (float) Math.cos(a) * head, (float) Math.sin(a) * head), 0.05f * size * (0.6f + 0.6f * s.hash(i + 60)), fade,
                    i % 3 == 0 ? s.other : s.rgb);
        }
        float flash = Math.max(0, 1 - t * 2.4f);
        fx.ball(ZERO, 0.6f * size * (0.6f + 0.4f * open), 1, flash, s.rgb);
        fx.star(ZERO, 0.75f * size * (0.5f + 0.5f * open), flash, WorldFx.mix(s.rgb, 0xFFFFFF, 0.5f));
    }

    /** Where a thrown piece is after {@code seconds}: it slows down in the air and falls. */
    private static Vector3f thrown(Strike s, int i, float seconds, float size, float speed, float gravity) {
        float a = WorldFx.TAU * s.hash(i), y = 0.1f + 1.1f * s.hash(i + 100), v = speed * (0.55f + 0.7f * s.hash(i + 200));
        float d = (1 - (float) Math.exp(-3.2f * seconds)) / 3.2f;
        Vector3f p = plane(s, (float) Math.cos(a) * v * d, (float) Math.sin(a) * v * 0.6f * d).mul(size);
        Vector3f toward = new Vector3f(s.right).cross(s.up).mul(v * 0.35f * d * size * s.hash(i + 300));
        return p.add(toward).add(0, (y * d * 1.4f - gravity * seconds * seconds) * size, 0);
    }

    /** Pieces of crystal breaking off the target. */
    private static void shards(WorldFx fx, Strike s, float seconds, float t, float size) {
        float flash = Math.max(0, 1 - t * 3.5f);
        fx.ball(ZERO, 0.5f * size, 1, flash, s.rgb);
        int count = s.crit ? 20 : 14;
        for (int i = 0; i < count; i++) {
            Vector3f p = thrown(s, i, seconds, size, 3.4f, 2.6f);
            float half = (0.045f + 0.07f * s.hash(i + 400)) * size * Math.min(1, (1 - t) * 2.6f);
            Quaternionf turn = new Quaternionf().rotationXYZ(s.hash(i + 500) * 6 + seconds * 9, s.hash(i + 600) * 6 + seconds * 7, 0);
            shard(fx, p, turn, half, WorldFx.mix(s.rgb, s.other, s.hash(i + 700)));
            fx.ball(p, half * 2.2f, 0, 0.5f * (1 - t), s.rgb);
        }
    }

    /** A long crystal with eight sides; only the ones in sight are drawn. */
    private static void shard(WorldFx fx, Vector3f at, Quaternionf turn, float half, int rgb) {
        Vector3f top = turn.transform(new Vector3f(0, half * 1.9f, 0)).add(at), bottom = turn.transform(new Vector3f(0, -half * 1.2f, 0)).add(at);
        for (int i = 0; i < 4; i++) {
            float a = WorldFx.TAU * i / 4, b = WorldFx.TAU * (i + 1) / 4;
            Vector3f pa = turn.transform(new Vector3f((float) Math.cos(a) * half * 0.62f, 0, (float) Math.sin(a) * half * 0.62f)).add(at);
            Vector3f pb = turn.transform(new Vector3f((float) Math.cos(b) * half * 0.62f, 0, (float) Math.sin(b) * half * 0.62f)).add(at);
            face(fx, at, top, pa, pb, rgb);
            face(fx, at, bottom, pa, pb, rgb);
        }
    }

    private static void face(WorldFx fx, Vector3f middle, Vector3f a, Vector3f b, Vector3f c, int rgb) {
        Vector3f normal = new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a));
        if (normal.lengthSquared() < 1e-14f) return;
        normal.normalize();
        if (normal.dot(new Vector3f(a).sub(middle)) < 0) normal.negate();
        if (normal.dot(fx.at.x + a.x, fx.at.y + a.y, fx.at.z + a.z) > 0) return;
        fx.shape(FxShapes.SOLID, 0.95f, 0, FxShapes.light(normal));
        fx.vertex(a, 0, 1, 1, rgb);
        fx.vertex(b, 0, 0, 1, rgb);
        fx.vertex(c, 1, 0, 1, rgb);
        fx.vertex(a, 0, 1, 1, rgb);
    }

    private static void stars(WorldFx fx, Strike s, float seconds, float t, float size) {
        fx.star(ZERO, 0.6f * size * (1 - t), Math.max(0, 1 - t * 2.5f), s.rgb);
        int count = s.crit ? 11 : 7;
        for (int i = 0; i < count; i++) {
            Vector3f p = thrown(s, i, seconds, size, 2.9f, 1.5f);
            float half = (0.075f + 0.06f * s.hash(i + 400)) * size * Math.min(1, t * 9) * Math.min(1, (1 - t) * 3);
            if (half < 0.004f) continue;
            float spin = (s.hash(i + 500) - 0.5f) * 14 * seconds + s.hash(i + 600) * 6, sway = (float) Math.sin(seconds * 6 + i) * 0.7f;
            float cos = (float) Math.cos(spin), sin = (float) Math.sin(spin);
            Vector3f out = new Vector3f(s.right).cross(s.up);
            Vector3f x = new Vector3f(s.right).mul((float) Math.cos(sway)).add(out.mul((float) Math.sin(sway)));
            Vector3f y = new Vector3f(s.up);
            FxShapes.star(fx, p, new Vector3f(x).mul(cos).add(new Vector3f(y).mul(sin)),
                    new Vector3f(y).mul(cos).sub(new Vector3f(x).mul(sin)), half, 1, WorldFx.mix(s.rgb, s.other, s.hash(i + 700)));
            fx.second(s.other);
        }
    }

    /** A bolt from the sky into the place that was hit. */
    private static void lightning(WorldFx fx, Strike s, float seconds, float t, float size, float floor) {
        // three shapes one after another, each weaker, look like one flickering discharge
        int step = Math.min(3, (int) (seconds / 0.075f));
        float inside = seconds / 0.075f - step;
        float power = step < 3 ? (1 - 0.55f * inside) * (1 - 0.18f * step) : 0.42f * (1 - t) / 0.55f;
        int seed = s.seed + step * 977;
        Vector3f sky = new Vector3f((s.hash(1) - 0.5f) * 1.6f, 6.5f, (s.hash(2) - 0.5f) * 1.6f);
        Vector3f[] main = FxShapes.bolt(sky, ZERO, 17, 0.75f, seed);
        FxShapes.line(fx, main, 0.24f * size, power, 0.17f, 0.95f, i -> s.rgb);
        for (int i = 0; i < (s.crit ? 6 : 4); i++) {
            Vector3f from = main[3 + (int) (WorldFx.hash(seed + i * 7) * 11)];
            Vector3f to = new Vector3f(from).add((WorldFx.hash(seed + i * 7 + 1) - 0.5f) * 2.4f, -0.5f - WorldFx.hash(seed + i * 7 + 2), (WorldFx.hash(seed + i * 7 + 3) - 0.5f) * 2.4f);
            FxShapes.line(fx, FxShapes.bolt(from, to, 7, 0.35f, seed + i * 53), 0.1f * size, power * 0.8f, 0.16f, 0.8f, k -> s.other);
        }
        for (int i = 0; i < 6; i++) {
            float a = WorldFx.TAU * (i + WorldFx.hash(seed + 90 + i)) / 6, r = (0.4f + 0.5f * WorldFx.hash(seed + 80 + i)) * size;
            FxShapes.line(fx, FxShapes.bolt(ZERO, plane(s, (float) Math.cos(a) * r, (float) Math.sin(a) * r), 6, 0.22f, seed + i * 31),
                    0.07f * size, power, 0.17f, 0.9f, k -> s.rgb);
        }
        fx.ball(ZERO, 0.9f * size, 1, power * 0.8f, s.rgb);
        fx.star(ZERO, 0.8f * size, power, s.rgb);
        fx.second(s.other).shape(WorldFx.CIRCLE, out(t), 0, t);
        fx.at.sub(s.place.x, 0, s.place.z);
        fx.flat(floor, 1.6f * size, (1 - t) * 0.9f, s.rgb);
        fx.at.add(s.place.x, 0, s.place.z);
    }

    private static void circle(WorldFx fx, Strike s, float t, float size) {
        float in = out(t / 0.35f), late = Math.max(0, (t - 0.55f) / 0.45f);
        fx.shape(WorldFx.RUNE, 0.25f + 0.75f * in, WorldFx.turn(s.hash(3) + t * 0.22), late)
                .sprite(0, 0, 0, (0.8f + 0.12f * late) * size, Math.min(1, t * 9) * (1 - late), s.rgb);
        fx.star(ZERO, 0.6f * size * (1 - t), Math.max(0, 1 - t * 2.6f), s.rgb);
        for (int i = 0; i < 12; i++) {
            float a = WorldFx.TAU * (i / 12f + 0.3f * s.hash(i)), r = 0.72f * size * in * (1 + 0.25f * late);
            Vector3f p = plane(s, (float) Math.cos(a) * r, (float) Math.sin(a) * r).add(0, 0.35f * t * s.hash(i + 20) * size, 0);
            fx.ball(p, 0.045f * size, 1, (1 - t) * Math.min(1, t * 6), i % 2 == 0 ? s.rgb : s.other);
        }
    }

    private static void hearts(WorldFx fx, Strike s, float seconds, float t, float size) {
        int count = s.crit ? 9 : 6;
        for (int i = 0; i < count; i++) {
            float own = Math.max(0, Math.min(1, (t - i * 0.035f) / (1 - count * 0.035f)));
            if (own <= 0 || own >= 1) continue;
            float a = WorldFx.TAU * (i + 0.6f * s.hash(i)) / count, r = (0.2f + 0.45f * s.hash(i + 20)) * out(own * 1.6f) * size;
            Vector3f p = plane(s, (float) Math.cos(a) * r + 0.07f * (float) Math.sin(seconds * 7 + i * 2) * size, (float) Math.sin(a) * r * 0.55f)
                    .add(0, 0.75f * own * size * (0.7f + 0.5f * s.hash(i + 40)), 0);
            float pop = Math.min(1, own * 7), half = (0.085f + 0.05f * s.hash(i + 60)) * size
                    * (pop < 1 ? pop * (1.5f - 0.5f * pop) : 1) * Math.min(1, (1 - own) * 3.5f);
            heart(fx, s, p, half, (float) Math.sin(seconds * 5 + i) * 0.25f, WorldFx.mix(s.rgb, s.other, s.hash(i + 80) * 0.8f));
        }
    }

    /** A rounded heart facing the way the hit came from. */
    private static void heart(WorldFx fx, Strike s, Vector3f at, float half, float tilt, int rgb) {
        int n = 28;
        float cos = (float) Math.cos(tilt), sin = (float) Math.sin(tilt);
        Vector3f toward = new Vector3f(s.right).cross(s.up);
        Vector3f[][] ring = new Vector3f[3][n + 1];
        for (int layer = 0; layer < 3; layer++) {
            float scale = layer == 0 ? 1 : layer == 1 ? 0.72f : 0, lift = layer == 0 ? 0 : layer == 1 ? 0.3f : 0.42f;
            for (int i = 0; i <= n; i++) {
                double a = WorldFx.TAU * (i % n) / n;
                float x = (float) (Math.pow(Math.sin(a), 3) * 16) / 16 * scale;
                float y = (float) (13 * Math.cos(a) - 5 * Math.cos(2 * a) - 2 * Math.cos(3 * a) - Math.cos(4 * a) + 2) / 16 * scale;
                ring[layer][i] = plane(s, (x * cos - y * sin) * half, (x * sin + y * cos) * half)
                        .add(toward.x * lift * half, toward.y * lift * half, toward.z * lift * half).add(at);
            }
        }
        fx.ball(at, half * 2.3f, 0, 0.5f, rgb);
        for (int layer = 0; layer < 2; layer++) {
            for (int i = 0; i < n; i++) {
                float a = WorldFx.TAU * (i + 0.5f) / n;
                // light from the upper left, softer towards the middle
                float glow = 0.6f + (layer == 0 ? 0.36f : 0.16f) * (float) (Math.cos(a) * 0.8 - Math.sin(a) * 0.6);
                fx.shape(FxShapes.SOLID, 1, 0, Math.max(0.1f, Math.min(1, glow)));
                fx.vertex(ring[layer][i], 0, 0, 1, rgb);
                fx.vertex(ring[layer][i + 1], 1, 0, 1, rgb);
                fx.vertex(ring[layer + 1][i + 1], 1, 1, 1, rgb);
                fx.vertex(ring[layer + 1][i], 0, 1, 1, rgb);
            }
        }
    }
}
