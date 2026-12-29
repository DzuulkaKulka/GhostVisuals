package com.ghostvisuals.client.cosmetics;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * A bunch of balloons tied to your back. Every one floats up on a string of its own, they push each other
 * aside, bump against the ceiling and trail behind when you run.
 */
public final class Balloons {
    static final Identifier TEXTURE = Back.texture("balloons");
    private static final int COUNT = 5, STEPS = 2;
    private static final float SIZE = .74f / 16f, RADIUS = .23f, DT = .05f / STEPS;
    private static final float[] STRING = {1.95f, 1.5f, 1.62f, 1.22f, 1.3f};
    /** Where each one likes to be: around you and away from straight up, in degrees. 0 is behind your back. */
    private static final float[] AROUND = {10, -62, 74, -18, 128}, AWAY = {14, 27, 29, 40, 24};

    private static Object level;
    private static Vec3 anchorBefore;
    private static final Vec3[] place = new Vec3[COUNT], before = new Vec3[COUNT], speed = new Vec3[COUNT];
    private static boolean out;
    private static double time;

    private Balloons() {}

    public static void register() {
        LevelRenderEvents.COLLECT_SUBMITS.register(Balloons::render);
    }

    /** One tick of the game, twenty a second. */
    public static void tick(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (Back.worn() != Back.BALLOONS || player == null || mc.level == null || !player.isAlive() || player.isInvisible() || player.isSpectator()) {
            out = false;
            return;
        }
        if (mc.isPaused()) return;
        time += .05;
        Vec3 anchor = Kite.anchor(player, player.position(), player.yBodyRot);
        boolean fresh = !out || level != mc.level || anchor.distanceToSqr(anchorBefore) > 36;
        Vec3 from = fresh ? anchor : anchorBefore;
        level = mc.level;
        anchorBefore = anchor;
        out = true;
        for (int i = 0; i < COUNT; i++) {
            if (fresh) {
                place[i] = anchor.add(home(i, player.yBodyRot).scale(STRING[i]));
                speed[i] = Vec3.ZERO;
            }
            before[i] = place[i];
        }
        if (fresh) return;
        for (int step = 1; step <= STEPS; step++) {
            Vec3 tied = from.lerp(anchor, step / (double) STEPS);
            for (int i = 0; i < COUNT; i++) move(mc, player, i, tied);
        }
    }

    private static Vec3 home(int i, float yaw) {
        double around = Math.toRadians(yaw - 90 + AROUND[i]), away = Math.toRadians(AWAY[i]);
        return new Vec3(Math.cos(around) * Math.sin(away), Math.cos(away), Math.sin(around) * Math.sin(away));
    }

    private static void move(Minecraft mc, LocalPlayer player, int i, Vec3 tied) {
        // up it goes, slowed by the air, and gently to its own side
        Vec3 want = tied.add(home(i, player.yBodyRot).scale(STRING[i])).subtract(place[i]);
        double wind = .5 * Math.sin(time * .7 + i * 1.9) + .35 * Math.sin(time * 1.63 + i * 3.1), cross = .5 * Math.sin(time * .57 + i * 2.7);
        Vec3 push = new Vec3(want.x * 3.4 + wind, 10.5, want.z * 3.4 + cross).subtract(speed[i].multiply(1.3, 2.6, 1.3));
        for (int k = 0; k < COUNT; k++) {
            if (k == i) continue;
            Vec3 gap = place[i].subtract(place[k]);
            double far = gap.length(), near = RADIUS * 2.15 - far;
            if (near > 0) push = push.add((far < 1e-3 ? new Vec3(.01 * (i - k), 0, .01) : gap.scale(1 / far)).scale(near * 130));
        }
        speed[i] = speed[i].add(push.scale(DT));
        Vec3 next = place[i].add(speed[i].scale(DT));
        // the string only pulls, it never pushes
        Vec3 line = next.subtract(tied);
        double length = line.length();
        if (length > STRING[i]) {
            Vec3 end = line.scale(1 / length);
            next = tied.add(end.scale(STRING[i]));
            speed[i] = next.subtract(place[i]).scale(1 / DT);
            if (speed[i].lengthSqr() > 400) speed[i] = speed[i].normalize().scale(20);
        }
        // blocks stop it on each axis apart, so it slides along ceilings and walls
        Vec3 at = place[i];
        boolean stuck = !free(mc, player, at);
        for (int axis = 0; axis < 3; axis++) {
            Vec3 to = axis == 0 ? new Vec3(at.x, next.y, at.z) : axis == 1 ? new Vec3(next.x, at.y, at.z) : new Vec3(at.x, at.y, next.z);
            if (stuck || free(mc, player, to)) at = to;
            else speed[i] = axis == 0 ? new Vec3(speed[i].x * .9, speed[i].y * -.25, speed[i].z * .9)
                    : axis == 1 ? new Vec3(speed[i].x * -.3, speed[i].y, speed[i].z) : new Vec3(speed[i].x, speed[i].y, speed[i].z * -.3);
        }
        // left behind a corner: the string pulls it through
        if (at.distanceTo(tied) > STRING[i] + .7) at = next;
        place[i] = at;
    }

    private static boolean free(Minecraft mc, LocalPlayer player, Vec3 p) {
        return mc.level.noBlockCollision(player, new AABB(p.x - RADIUS, p.y - RADIUS, p.z - RADIUS, p.x + RADIUS, p.y + RADIUS + .02, p.z + RADIUS));
    }

    // ── drawing ───────────────────────────────────────────────────────

    private static void render(LevelRenderContext ctx) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (!out || player == null || mc.level != level || Back.worn() != Back.BALLOONS) return;
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 camera = mc.gameRenderer.mainCamera().position();
        Vec3 feet = new Vec3(Mth.lerp(pt, player.xo, player.getX()), Mth.lerp(pt, player.yo, player.getY()), Mth.lerp(pt, player.zo, player.getZ()));
        Vector3f tied = Kite.relative(Kite.anchor(player, feet, Mth.rotLerp(pt, player.yBodyRotO, player.yBodyRot)), camera);
        Vector3f[] at = new Vector3f[COUNT];
        Vec3 middle = Vec3.ZERO;
        for (int i = 0; i < COUNT; i++) {
            Vec3 now = before[i].lerp(place[i], pt);
            at[i] = Kite.relative(now, camera);
            middle = middle.add(now.scale(1.0 / COUNT));
        }
        BlockPos pos = BlockPos.containing(middle.x, middle.y, middle.z);
        int light = Math.max(5, mc.level.getBrightness(LightLayer.BLOCK, pos)) << 4 | mc.level.getBrightness(LightLayer.SKY, pos) << 20;
        Back.draw(ctx.poseStack(), ctx.submitNodeCollector(), TEXTURE, light, .35f, sink -> put(sink, tied, at, time + pt * .05, true));
    }

    /** The small ones above the figure in the menu; space is the torso's own. */
    static void inMenu(BackShape.Sink torso) {
        double t = System.nanoTime() / 1e9;
        // blocks with y up instead of pixels with y down, the back stays at +z
        Matrix4f blocks = new Matrix4f().scale(-16, -16, 16);
        BackShape.Sink sink = (corners, at, mirrored) -> torso.part(corners, new Matrix4f(blocks).mul(at), mirrored);
        Vector3f tied = new Vector3f(0, -.2f, .16f);
        Vector3f[] at = new Vector3f[COUNT];
        for (int i = 0; i < COUNT; i++) {
            Vec3 way = home(i, 180);
            float sway = (float) (.05 * Math.sin(t * .9 + i * 1.9)), bob = (float) (.03 * Math.sin(t * 1.4 + i * 2.6));
            at[i] = new Vector3f((float) way.x, (float) way.y, (float) way.z).mul(STRING[i] * .93f).add(sway, bob, .04f * (float) Math.sin(t * .7 + i)).add(tied);
        }
        put(sink, tied, at, t, false);
    }

    private static void put(BackShape.Sink sink, Vector3f tied, Vector3f[] at, double time, boolean eye) {
        BackShape shape = Back.shape("balloons");
        Vector3f up = new Vector3f(0, 1, 0);
        for (int i = 0; i < at.length; i++) {
            Vector3f line = new Vector3f(at[i]).sub(tied);
            float slack = Math.max(0, STRING[i] - line.length());
            // the knot hangs towards the string, more so on a tight one
            Quaternionf lean = new Quaternionf().slerp(new Quaternionf().rotationTo(up, new Vector3f(line).normalize()), Math.max(0, .75f - slack));
            Matrix4f balloon = new Matrix4f().translation(at[i]).rotate(lean).rotateY(i * 1.3f + .25f * (float) Math.sin(time * .5 + i * 2)).scale(SIZE, -SIZE, -SIZE);
            // nothing right in front of your eyes
            if (!eye || at[i].lengthSquared() > .3f) shape.part(sink, "balloon" + i, balloon);
            Vector3f knot = balloon.transformPosition(new Vector3f(0, 6.2f, 0)), last = tied;
            for (int k = 1; k <= 8; k++) {
                float s = k / 8f;
                Vector3f next = new Vector3f(tied).lerp(knot, s).sub(0, (.05f + slack * .6f) * 4 * s * (1 - s) * (1 - .4f * s), 0);
                Kite.thread(sink, shape, last, next, .016f, eye);
                last = next;
            }
        }
        if (!eye || tied.lengthSquared() > .64f) shape.part(sink, "tie", new Matrix4f().translation(tied).scale(SIZE));
    }
}
