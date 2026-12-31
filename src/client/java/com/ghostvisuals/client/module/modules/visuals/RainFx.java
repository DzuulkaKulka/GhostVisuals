package com.ghostvisuals.client.module.modules.visuals;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Ambience rain: thin streaks falling around the camera, a small circle where each one lands,
 * little splashes on the player and, now and then, a drop on the lens.
 */
public final class RainFx {
    private static final int DROPS = 750, MAX_RIPPLES = 260, LENS = 6;
    private static final float RADIUS = 15f, ABOVE = 13f;
    private static final float RIPPLE_LIFE = 0.5f, SPLASH_LIFE = 0.55f, LENS_LIFE = 2.2f;
    private static final int TINT = 0xE4F0FF;

    private static final class Drop { double x, y, z, ground; float speed; boolean live; }
    private record Ripple(Vec3 at, long born, float size) {}
    private record Splash(Vec3 offset, long born, float turn) {}
    private static final class Lens { float x, y, radius, age = LENS_LIFE, slide; }

    private static final Drop[] drops = new Drop[DROPS];
    private static final List<Ripple> ripples = new ArrayList<>();
    private static final List<Splash> splashes = new ArrayList<>();
    private static final Lens[] lens = new Lens[LENS];
    private static final Random random = new Random();
    private static ClientLevel level;
    private static long last, lastLens;
    private static float nextSplash, nextLens;

    private static final int RING = 16;
    private static final float[] COS = new float[RING], SIN = new float[RING];

    static {
        for (int i = 0; i < RING; i++) {
            COS[i] = (float) Math.cos(WorldDraw.TAU * i / RING);
            SIN[i] = (float) Math.sin(WorldDraw.TAU * i / RING);
        }
        for (int i = 0; i < DROPS; i++) drops[i] = new Drop();
        for (int i = 0; i < LENS; i++) lens[i] = new Lens();
    }

    private RainFx() {}

    static void render(LevelRenderContext ctx) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel now = mc.level;
        if (now == null || mc.player == null || !Sky.prettyRain()) {
            clear();
            return;
        }
        float rain = now.getRainLevel(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
        long time = System.nanoTime();
        float dt = last == 0 || now != level || mc.isPaused() ? 0f : Math.min(0.05f, (time - last) * 1e-9f);
        last = time;
        if (now != level) {
            clear();
            level = now;
            last = time;
        }
        Vec3 camera = mc.gameRenderer.mainCamera().position();
        long millis = System.currentTimeMillis();
        int wanted = rain <= 0.05f ? 0 : (int) (DROPS * Math.min(1f, rain));

        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = 0; i < DROPS; i++) {
            Drop d = drops[i];
            if (i >= wanted) { d.live = false; continue; }
            if (d.live) {
                d.y -= d.speed * dt;
                boolean far = Math.abs(d.x - camera.x) > RADIUS || Math.abs(d.z - camera.z) > RADIUS;
                if (d.y <= d.ground) {
                    double dx = d.x - camera.x, dz = d.z - camera.z;
                    if (!far && dx * dx + dz * dz < 144 && Math.abs(d.ground - camera.y) < 16 && ripples.size() < MAX_RIPPLES) {
                        ripples.add(new Ripple(new Vec3(d.x, d.ground + 0.015, d.z), millis, 0.18f + random.nextFloat() * 0.2f));
                    }
                    spawn(d, now, camera, pos, false);
                } else if (far) {
                    spawn(d, now, camera, pos, true);
                }
            } else {
                spawn(d, now, camera, pos, true);
            }
        }
        ripples.removeIf(r -> millis - r.born > RIPPLE_LIFE * 1000);
        splashes.removeIf(s -> millis - s.born > SPLASH_LIFE * 1000);

        boolean wet = wanted > 0 && !mc.player.isUnderWater() && rainsAt(now, mc.player.blockPosition().above(), pos);
        nextSplash -= dt;
        if (wet && nextSplash <= 0f) {
            nextSplash = 0.35f + random.nextFloat() * 0.7f;
            boolean head = random.nextInt(3) == 0;
            double side = head ? random.nextFloat() * 0.3f - 0.15f : (random.nextBoolean() ? 1 : -1) * (0.3f + random.nextFloat() * 0.06f);
            double yaw = Math.toRadians(mc.player.yBodyRot);
            double height = (head ? 1.84 : 1.42) - (mc.player.isCrouching() ? 0.25 : 0);
            splashes.add(new Splash(new Vec3(Math.cos(yaw) * side, height, Math.sin(yaw) * side), millis, random.nextFloat() * WorldDraw.TAU));
        }

        if (ripples.isEmpty() && splashes.isEmpty() && wanted == 0) return;
        Vec3 feet = mc.player.getPosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
        boolean seen = !mc.options.getCameraType().isFirstPerson();
        List<Ripple> rings = List.copyOf(ripples);
        List<Splash> hits = seen ? List.copyOf(splashes) : List.of();
        float light = 0.45f + 0.55f * Math.max(0f, Math.min(1f, now.getSkyDarken() > 0 ? 1f - now.getSkyDarken() / 11f : 1f));
        WorldDraw.submit(ctx, WorldDraw.WHITE, (m, vc) -> {
            for (Drop d : drops) {
                if (!d.live) continue;
                Vector3f low = WorldDraw.relative(new Vec3(d.x, d.y, d.z));
                // too close to the eye a streak becomes a fat bar across the screen
                float flat = low.x * low.x + low.z * low.z;
                if (flat < 1.2f) continue;
                float high = low.y + 0.35f + d.speed * 0.025f;
                float k = 0.01f / (float) Math.sqrt(flat), sx = -low.z * k, sz = low.x * k;
                int bottom = WorldDraw.argb(twice(0.72f * light * Math.min(1f, flat / 9f)), TINT), top = WorldDraw.argb(0f, TINT);
                WorldDraw.vertex(vc, m, low.x - sx, low.y, low.z - sz, bottom);
                WorldDraw.vertex(vc, m, low.x + sx, low.y, low.z + sz, bottom);
                WorldDraw.vertex(vc, m, low.x + sx, high, low.z + sz, top);
                WorldDraw.vertex(vc, m, low.x - sx, high, low.z - sz, top);
            }
            for (Ripple r : rings) {
                float t = Math.max(0f, Math.min(1f, (millis - r.born) / (RIPPLE_LIFE * 1000)));
                ring(vc, m, WorldDraw.relative(r.at), r.size * (1f - (1f - t) * (1f - t)), (1f - t * t) * light);
            }
            for (Splash s : hits) {
                float t = Math.max(0f, Math.min(1f, (millis - s.born) / (SPLASH_LIFE * 1000)));
                Vector3f middle = WorldDraw.relative(feet.add(s.offset));
                ring(vc, m, middle, 0.06f + 0.22f * t, 1f - t);
                for (int i = 0; i < 5; i++) {
                    float a = s.turn + WorldDraw.TAU * i / 5f;
                    Vector3f at = WorldDraw.circle(middle, 0.22f * t, a, 0.34f * t - 0.42f * t * t);
                    Vector3f tail = WorldDraw.circle(middle, 0.22f * t * 0.7f, a, (0.34f * t - 0.42f * t * t) * 0.7f);
                    WorldDraw.line(vc, m, tail, at, 0.016f, WorldDraw.argb(1f - t * t, TINT));
                }
            }
        });
    }

    /** A thin circle lying flat, seen from above. */
    private static void ring(com.mojang.blaze3d.vertex.VertexConsumer vc, com.mojang.blaze3d.vertex.PoseStack.Pose m,
                             Vector3f middle, float radius, float alpha) {
        float inner = Math.max(0f, radius - 0.05f);
        int bright = WorldDraw.argb(twice(alpha), TINT), soft = WorldDraw.argb(twice(alpha * 0.45f), TINT);
        // the shader lights the two sides differently: the corners go round so that the bright side is up
        // corners nobody can tell apart from a few blocks away are left out
        int step = middle.lengthSquared() > 25f ? 2 : 1;
        for (int i = 0; i < RING; i += step) {
            int j = (i + step) % RING;
            WorldDraw.vertex(vc, m, middle.x + COS[j] * radius, middle.y, middle.z + SIN[j] * radius, bright);
            WorldDraw.vertex(vc, m, middle.x + COS[i] * radius, middle.y, middle.z + SIN[i] * radius, bright);
            WorldDraw.vertex(vc, m, middle.x + COS[i] * inner, middle.y, middle.z + SIN[i] * inner, soft);
            WorldDraw.vertex(vc, m, middle.x + COS[j] * inner, middle.y, middle.z + SIN[j] * inner, soft);
        }
    }

    /** The opacity of two layers on top of each other, so one is enough. */
    private static float twice(float alpha) {
        float left = 1f - Math.max(0f, Math.min(1f, alpha));
        return 1f - left * left;
    }

    private static boolean rainsAt(ClientLevel world, BlockPos at, BlockPos.MutableBlockPos pos) {
        pos.set(at);
        return world.getHeight(Heightmap.Types.MOTION_BLOCKING, at.getX(), at.getZ()) <= at.getY()
                && world.getPrecipitationAt(pos) == Biome.Precipitation.RAIN;
    }

    private static void spawn(Drop d, ClientLevel world, Vec3 camera, BlockPos.MutableBlockPos pos, boolean anywhere) {
        d.x = camera.x + (random.nextDouble() * 2 - 1) * RADIUS;
        d.z = camera.z + (random.nextDouble() * 2 - 1) * RADIUS;
        int x = (int) Math.floor(d.x), z = (int) Math.floor(d.z);
        int top = world.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
        pos.set(x, top - 1, z);
        var state = world.getBlockState(pos);
        var fluid = state.getFluidState();
        double ground = top;
        if (!fluid.isEmpty()) {
            ground = top - 1 + fluid.getHeight(world, pos);
        } else {
            var shape = state.getCollisionShape(world, pos);
            if (!shape.isEmpty()) ground = top - 1 + Math.min(1.5, shape.max(net.minecraft.core.Direction.Axis.Y));
        }
        double high = camera.y + ABOVE;
        d.speed = 13f + random.nextFloat() * 6f;
        d.ground = ground;
        d.y = anywhere ? Math.max(ground, camera.y - 6) + random.nextDouble() * Math.max(0.1, high - Math.max(ground, camera.y - 6))
                : high - random.nextDouble() * 2;
        pos.set(x, Math.max(top, (int) Math.floor(camera.y)), z);
        // under a roof above the camera, in a desert or in the cold there is no streak
        d.live = ground < high && world.getPrecipitationAt(pos) == Biome.Precipitation.RAIN;
    }

    /** Advances the drops on the lens; returns x, y, radius, strength for each, or null when there are none. */
    public static float[] lensDrops() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null && level != null) { // left the world: let go of it
            clear();
            level = null;
        }
        if (mc.level == null || mc.player == null || !Sky.screenDrops()) {
            for (Lens l : lens) l.age = LENS_LIFE;
            lastLens = 0;
            return null;
        }
        long time = System.nanoTime();
        float dt = lastLens == 0 || mc.isPaused() ? 0f : Math.min(0.05f, (time - lastLens) * 1e-9f);
        lastLens = time;
        float rain = mc.level.getRainLevel(1f);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        nextLens -= dt;
        if (rain > 0.3f && nextLens <= 0f && !mc.player.isUnderWater()
                && rainsAt(mc.level, mc.player.blockPosition().above(), pos)) {
            // looking up catches more rain
            float up = Math.max(0f, -mc.player.getXRot() / 90f);
            nextLens = (0.6f + random.nextFloat() * 1.6f) * (1f - 0.6f * up);
            for (Lens l : lens) {
                if (l.age < LENS_LIFE) continue;
                l.x = 0.06f + random.nextFloat() * 0.88f;
                l.y = 0.3f + random.nextFloat() * 0.65f;
                l.radius = 0.016f + random.nextFloat() * 0.026f;
                l.slide = 0.012f + random.nextFloat() * 0.05f;
                l.age = 0f;
                break;
            }
        }
        float[] out = null;
        for (int i = 0; i < LENS; i++) {
            Lens l = lens[i];
            if (l.age >= LENS_LIFE) continue;
            l.age += dt;
            float t = Math.min(1f, l.age / LENS_LIFE);
            l.y -= l.slide * t * dt;
            if (out == null) out = new float[LENS * 4];
            out[i * 4] = l.x;
            out[i * 4 + 1] = l.y;
            out[i * 4 + 2] = l.radius * Math.min(1f, 0.6f + l.age * 5f);
            out[i * 4 + 3] = Math.min(1f, (1f - t) * 2.2f);
        }
        return out;
    }

    private static void clear() {
        ripples.clear();
        splashes.clear();
        for (Drop d : drops) d.live = false;
        last = 0;
    }
}
