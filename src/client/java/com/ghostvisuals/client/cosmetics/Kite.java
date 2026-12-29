package com.ghostvisuals.client.cosmetics;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * A kite on a string tied to your back. It hangs in a wind that blows from the front of you: a spring pulls it
 * to its place up behind your shoulder, the string holds it back when you run and the tail trails after it.
 */
public final class Kite {
    static final Identifier TEXTURE = Back.texture("kite");
    private static final float STRING = 2.5f, SIZE = .68f / 16f, TAIL_STEP = .14f, DT = .05f;
    private static final int TAIL = 11;

    private static Object level;
    private static Vec3 place, before, speed = Vec3.ZERO, anchorBefore;
    private static final Vec3[] tail = new Vec3[TAIL], tailBefore = new Vec3[TAIL];
    private static float wind, windBefore, rise = 48, length = STRING, roll, rollBefore;
    private static float freeRise = 48, freeLength = STRING;
    /** Off to the side by this much, so it stays in view and the string is not over your head. */
    private static final double ASIDE = .85;
    private static double time;

    private Kite() {}

    public static void register() {
        LevelRenderEvents.COLLECT_SUBMITS.register(Kite::render);
    }

    // ── flying ────────────────────────────────────────────────────────

    /** Where the string is tied. */
    private static Vec3 anchor(LocalPlayer player, Vec3 feet, float yaw) {
        double up = player.isSwimming() || player.isFallFlying() ? .45 : player.isCrouching() ? 1.0 : 1.2;
        double a = Math.toRadians(yaw);
        return feet.add(Math.sin(a) * .2, up, -Math.cos(a) * .2);
    }

    /** One tick of the game, twenty a second. */
    public static void tick(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (Back.worn() != Back.KITE || player == null || mc.level == null || !player.isAlive() || player.isInvisible() || player.isSpectator()) {
            place = null;
            return;
        }
        if (mc.isPaused()) return;
        time += DT;
        Vec3 anchor = anchor(player, player.position(), player.yBodyRot);
        boolean fresh = place == null || level != mc.level || anchor.distanceToSqr(anchorBefore) > 36;
        Vec3 moved = fresh ? Vec3.ZERO : anchor.subtract(anchorBefore);
        Vec3 steps = fresh ? Vec3.ZERO : new Vec3(player.getX() - player.xo, 0, player.getZ() - player.zo);
        double pace = steps.length();
        level = mc.level;
        anchorBefore = anchor;

        // it flies behind your back, or on the other side of where you go
        float behind = pace > .05 ? (float) Math.atan2(-steps.z, -steps.x) : (float) Math.toRadians(player.yBodyRot - 90);
        windBefore = wind;
        wind = fresh ? behind : wind + turn(behind - wind) * (pace > .05 ? .11f : .06f);
        if (fresh) windBefore = wind;

        double sway = Math.toRadians(16 * Math.sin(time * .53) + 9 * Math.sin(time * 1.37 + 1));
        double bob = 7 * Math.sin(time * .7) + 4 * Math.sin(time * 1.9 + 2);
        if (fresh || player.tickCount % 3 == 0) lookForRoom(mc, player, anchor, pace > .2 ? 41 : 48);
        rise = fresh ? freeRise : rise + (freeRise - rise) * .08f;
        length = fresh ? freeLength : length + (freeLength - length) * (freeLength < length ? .3f : .06f);
        Vec3 target = anchor.add(direction(wind + ASIDE + sway, rise + bob * Math.min(1, length / STRING)).scale(length * .97));

        before = place;
        rollBefore = roll;
        if (fresh) {
            place = before = target;
            speed = Vec3.ZERO;
            roll = rollBefore = 0;
        } else {
            // a gust now and then
            double gust = Math.max(0, Math.sin(time * .83) * Math.sin(time * .31 + 2) - .35) * 6;
            Vec3 pull = target.subtract(place).scale(14).subtract(speed.subtract(moved.scale(.65 / DT)).scale(4.6))
                    .add(direction(wind + 1.57, 0).scale(gust * Math.sin(time * 2.3))).add(0, gust * .5, 0);
            speed = speed.add(pull.scale(DT));
            place = place.add(speed.scale(DT));
            Vec3 line = place.subtract(anchor);
            double far = line.length(), near = Math.min(1.3, length * .8);
            if (far > length || far < near) {
                Vec3 out = far < 1e-4 ? new Vec3(0, 1, 0) : line.scale(1 / far);
                place = anchor.add(out.scale(far > length ? length : near));
                double along = speed.subtract(moved.scale(1 / DT)).dot(out);
                if (far > length == along > 0) speed = speed.subtract(out.scale(along));
            }
            HitResult wall = mc.level.clip(new ClipContext(anchor, place, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            if (wall.getType() != HitResult.Type.MISS) {
                Vec3 to = wall.getLocation().subtract(anchor);
                place = anchor.add(to.scale(Math.max(.2, 1 - .5 / Math.max(.5, to.length()))));
                speed = speed.scale(.6);
            }
            double sideways = speed.subtract(moved.scale(.5 / DT)).dot(direction(wind + 1.57, 0));
            float lean = (float) Mth.clamp(sideways * .16, -.6, .6) + .07f * (float) Math.sin(time * 2.1);
            roll += (lean - roll) * .2f;
        }
        swing(fresh);
    }

    private static float turn(float a) {
        return (float) Math.IEEEremainder(a, Math.PI * 2);
    }

    private static Vec3 direction(double around, double degreesUp) {
        double up = Math.toRadians(degreesUp);
        return new Vec3(Math.cos(around) * Math.cos(up), Math.sin(up), Math.sin(around) * Math.cos(up));
    }

    /** Under a roof or by a wall it takes another angle, and a shorter string when nothing else is left. */
    private static void lookForRoom(Minecraft mc, LocalPlayer player, Vec3 anchor, float usual) {
        double best = -1;
        for (float up : new float[]{usual, 32, 18, 76}) {
            HitResult hit = mc.level.clip(new ClipContext(anchor, anchor.add(direction(wind + ASIDE, up).scale(STRING + .6)),
                    ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
            double free = hit.getType() == HitResult.Type.MISS ? STRING : hit.getLocation().distanceTo(anchor) - .6;
            if (free > best + .3) {
                best = free;
                freeRise = up;
            }
            if (free >= STRING) break;
        }
        freeLength = (float) Mth.clamp(best, .8, STRING);
    }

    /** The tail: a chain of points that fall, get blown away and stay one step from each other. */
    private static void swing(boolean fresh) {
        Vec3 root = foot(place, anchorBefore, wind, roll);
        Vec3 away = direction(wind, 0);
        for (int i = 0; i < TAIL; i++) {
            if (fresh) {
                tail[i] = tailBefore[i] = root.add(0, -TAIL_STEP * i, 0);
                continue;
            }
            Vec3 now = tail[i];
            double flutter = Math.sin(time * 6.5 - i * .75) * .009;
            tail[i] = now.add(now.subtract(tailBefore[i]).scale(.84)).add(away.scale(.011))
                    .add(-away.z * flutter, -.014, away.x * flutter);
            tailBefore[i] = now;
        }
        tail[0] = root;
        for (int i = 1; i < TAIL; i++) {
            Vec3 link = tail[i].subtract(tail[i - 1]);
            double far = link.length();
            tail[i] = tail[i - 1].add(far < 1e-4 ? new Vec3(0, -TAIL_STEP, 0) : link.scale(TAIL_STEP / far));
        }
    }

    private static Vec3 foot(Vec3 place, Vec3 anchor, float wind, float roll) {
        Vector3f at = frame(new Vector3f(), relative(anchor, place), wind, roll).transformPosition(new Vector3f(0, 12.4f, 0));
        return place.add(at.x, at.y, at.z);
    }

    private static Vector3f relative(Vec3 v, Vec3 to) {
        return new Vector3f((float) (v.x - to.x), (float) (v.y - to.y), (float) (v.z - to.z));
    }

    // ── drawing ───────────────────────────────────────────────────────

    private static void render(LevelRenderContext ctx) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (place == null || before == null || player == null || mc.level != level || Back.worn() != Back.KITE) return;
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 camera = mc.gameRenderer.mainCamera().position();
        Vec3 feet = new Vec3(Mth.lerp(pt, player.xo, player.getX()), Mth.lerp(pt, player.yo, player.getY()), Mth.lerp(pt, player.zo, player.getZ()));
        Vec3 tied = anchor(player, feet, Mth.rotLerp(pt, player.yBodyRotO, player.yBodyRot));
        Vec3 kite = before.lerp(place, pt);
        float blows = windBefore + turn(wind - windBefore) * pt;
        Vector3f[] points = new Vector3f[TAIL];
        for (int i = 0; i < TAIL; i++) points[i] = relative(tailBefore[i].lerp(tail[i], pt), camera);
        BlockPos pos = BlockPos.containing(kite.x, kite.y, kite.z);
        int light = Math.max(5, mc.level.getBrightness(LightLayer.BLOCK, pos)) << 4 | mc.level.getBrightness(LightLayer.SKY, pos) << 20;
        Vector3f from = relative(tied, camera), at = relative(kite, camera);
        float leaning = Mth.lerp(pt, rollBefore, roll);
        Back.draw(ctx.poseStack(), ctx.submitNodeCollector(), TEXTURE, light, 0, sink -> put(sink, from, at, blows, leaning, points, true));
    }

    /** The small one above the figure in the menu; space is the torso's own. */
    static void inMenu(BackShape.Sink torso) {
        double t = System.nanoTime() / 1e9;
        // blocks with y up instead of pixels with y down, the back stays at +z
        Matrix4f blocks = new Matrix4f().scale(-16, -16, 16);
        BackShape.Sink sink = (corners, at, mirrored) -> torso.part(corners, new Matrix4f(blocks).mul(at), mirrored);
        float wind = (float) (Math.PI / 2 + .55 + .3 * Math.sin(t * .53) + .16 * Math.sin(t * 1.37 + 1));
        Vec3 up = direction(wind, 58 + 6 * Math.sin(t * .7) + 3 * Math.sin(t * 1.9 + 2)).scale(1.75);
        Vector3f from = new Vector3f(0, -.2f, .16f), at = relative(up, Vec3.ZERO).add(from);
        float roll = (float) (-.16 * Math.cos(t * .53) - .14 * Math.cos(t * 1.37 + 1));
        Vector3f[] points = new Vector3f[TAIL];
        points[0] = frame(at, new Vector3f(from), wind, roll).transformPosition(new Vector3f(0, 12.4f, 0));
        for (int i = 1; i < TAIL; i++) {
            float wave = (float) Math.sin(t * 4.2 - i * .7) * (.2f + .03f * i);
            points[i] = new Vector3f(wave, -1, .3f).normalize(TAIL_STEP * .8f).add(points[i - 1]);
        }
        put(sink, from, at, wind, roll, points, false);
    }

    /** From the pixels of the kite to blocks: its face looks at you and a little down. */
    private static Matrix4f frame(Vector3f at, Vector3f tied, float wind, float roll) {
        Vector3f face = new Vector3f(tied).sub(at).normalize().mul(.5f).add((float) -Math.cos(wind) * .5f, 0, (float) -Math.sin(wind) * .5f).normalize();
        Vector3f down = new Vector3f(0, -1, 0);
        down.sub(new Vector3f(face).mul(down.dot(face))).normalize();
        Vector3f side = new Vector3f(down).cross(face);
        return new Matrix4f(side.x, side.y, side.z, 0, down.x, down.y, down.z, 0, face.x, face.y, face.z, 0, at.x, at.y, at.z, 1).rotateZ(roll).scale(SIZE);
    }

    private static void put(BackShape.Sink sink, Vector3f tied, Vector3f at, float wind, float roll, Vector3f[] tail, boolean eye) {
        BackShape shape = Back.shape("kite");
        Matrix4f kite = frame(at, tied, wind, roll);
        shape.part(sink, "cloth", kite);
        // two short threads from the cross meet in a knot, the long one goes to your back
        Vector3f knot = kite.transformPosition(new Vector3f(0, 1.5f, 7));
        thread(sink, shape, kite.transformPosition(new Vector3f(0, -4, 0)), knot, .015f, false);
        thread(sink, shape, kite.transformPosition(new Vector3f(0, 6, 0)), knot, .015f, false);
        float slack = .1f + .12f * Math.max(0, STRING - knot.distance(tied));
        Vector3f last = tied;
        for (int i = 1; i <= 16; i++) {
            float s = i / 16f;
            Vector3f next = new Vector3f(tied).lerp(knot, s).sub(0, (eye ? slack : .06f) * 4 * s * (1 - s), 0);
            thread(sink, shape, last, next, .018f, eye);
            last = next;
        }
        for (int i = 1; i < tail.length; i++) {
            thread(sink, shape, tail[i - 1], tail[i], .018f, false);
            if (i % 2 == 0) {
                Vector3f along = new Vector3f(tail[i]).sub(tail[i - 1]).normalize();
                shape.part(sink, i % 4 == 0 ? "bow_a" : "bow_b", new Matrix4f().translation(tail[i])
                        .rotate(new Quaternionf().rotationTo(new Vector3f(0, -1, 0), along)).rotateY((float) -wind + 1.57f).scale(SIZE * .95f));
            }
        }
    }

    private static void thread(BackShape.Sink sink, BackShape shape, Vector3f a, Vector3f b, float thick, boolean eye) {
        Vector3f middle = new Vector3f(a).add(b).mul(.5f), along = new Vector3f(b).sub(a);
        // nothing right in front of your eyes
        if (eye && middle.lengthSquared() < .64f || along.lengthSquared() < 1e-8f) return;
        shape.part(sink, "line", new Matrix4f().translation(middle).rotate(new Quaternionf().rotationTo(new Vector3f(0, 1, 0), new Vector3f(along).normalize()))
                .scale(thick, along.length() * 1.04f, thick));
    }
}
