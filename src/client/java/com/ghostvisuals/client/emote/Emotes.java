package com.ghostvisuals.client.emote;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Dances for your own player. They only change how your game draws you: nothing is sent to the server,
 * so other players do not see them.
 */
public final class Emotes {

    public static final int COUNT = EmoteClips.ALL.length;
    /** The little dancers of the wheel are drawn as players with these numbers: -1000 for the first dance, -1001 for the next. */
    public static final int PREVIEW = -1000;

    private static final float FADE = .24f, SWITCH = .32f, PIXEL = .9375f / 16f, RAD = (float) Math.PI / 180f;
    /** Steps shorter than this many ticks do not end a dance. */
    private static final int LONG_WALK = 22;

    private static int current = -1;
    /** The dance on show; stays for a moment after the end, while the player goes back to normal. */
    private static int shown = -1;
    private static long started, changed, switched;
    private static float weightFrom;
    private static float[] before;
    private static Vec3 last;
    private static int walked, airborne;
    private static float yaw, yawBefore, walk, walkBefore;
    private static CameraType cameraBefore;

    private static final EmoteRig RIG = new EmoteRig();
    private static final Quaternionf A = new Quaternionf(), B = new Quaternionf();

    private Emotes() {}

    public static String name(int emote) {
        return EmoteClips.ALL[emote].name;
    }

    public static boolean playing() {
        return current >= 0;
    }

    public static int current() {
        return current;
    }

    public static void play(int emote) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || emote < 0 || emote >= COUNT) return;
        long now = now();
        if (current < 0 && mc.options.getCameraType().isFirstPerson()) {
            cameraBefore = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        }
        float weight = weight(now);
        if (weight > 0) {
            before = pose(now);
            switched = now;
        } else {
            before = null;
            yaw = yawBefore = player.yBodyRot;
            walk = walkBefore = 0;
        }
        fade(weight, now);
        current = shown = emote;
        started = now;
        last = player.position();
        walked = airborne = 0;
    }

    public static void stop() {
        if (current < 0) return;
        long now = now();
        fade(weight(now), now);
        current = -1;
        Minecraft mc = Minecraft.getInstance();
        // give the old view back, unless the player already changed it by hand
        if (cameraBefore != null && mc.options.getCameraType() == CameraType.THIRD_PERSON_FRONT) {
            mc.options.setCameraType(cameraBefore);
        }
        cameraBefore = null;
    }

    /** A few steps are fine and the dance goes on. A longer walk, fighting or getting hit ends it. */
    public static void tick(Minecraft mc) {
        if (current < 0) return;
        LocalPlayer player = mc.player;
        if (player == null || !player.isAlive()) {
            stop();
            shown = -1;
            return;
        }
        double dx = player.getX() - last.x, dy = player.getY() - last.y, dz = player.getZ() - last.z;
        boolean moving = dx * dx + dz * dz > .02 * .02;
        boolean thrown = dx * dx + dy * dy + dz * dz > 16;
        last = player.position();
        walked = moving ? walked + 1 : Math.max(0, walked - 2);
        airborne = player.onGround() || player.getAbilities().flying ? 0 : airborne + 1;
        walkBefore = walk;
        walk += ((moving ? 1 : 0) - walk) * .35f;
        yawBefore = yaw;
        // standing still you can look at yourself from every side; walking turns the body the way it goes
        if (moving) yaw += Mth.wrapDegrees(player.yBodyRot - yaw) * .3f;
        if (thrown || walked >= LONG_WALK || airborne > LONG_WALK || player.isShiftKeyDown() || player.swinging || player.hurtTime > 0
                || player.isUsingItem() || player.isPassenger() || player.isSwimming() || player.isFallFlying()) {
            stop();
        }
    }

    private static long now() {
        return System.nanoTime() / 1_000_000L;
    }

    private static void fade(float from, long now) {
        weightFrom = from;
        changed = now;
    }

    /** 0: the usual player, 1: the dance. */
    private static float weight(long now) {
        if (shown < 0) return 0;
        float t = (now - changed) / 1000f / FADE;
        return Math.clamp(weightFrom + (current >= 0 ? t : -t), 0f, 1f);
    }

    private static float ease(float x) {
        return x * x * (3 - 2 * x);
    }

    private static float[] pose(long now) {
        float[] p = EmoteClips.ALL[shown].at((now - started) / 1000f);
        float t = before == null ? 1 : (now - switched) / 1000f / SWITCH;
        if (t < 1) {
            t = ease(t);
            for (int i = 0; i < p.length; i++) {
                boolean turn = i >= EmoteRig.TURN && i < EmoteRig.LH;
                p[i] = turn ? before[i] + Mth.wrapDegrees(p[i] - before[i]) * t : Mth.lerp(t, before[i], p[i]);
            }
        }
        return p;
    }

    private static float partial() {
        return Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
    }

    /** Poses the skeleton for this player and tells how much of the dance to show. */
    private static float solve(int id, float walkAt, float walkSpeed) {
        if (preview(id)) {
            RIG.solve(EmoteClips.ALL[PREVIEW - id].at(now() / 1000f));
            return 1;
        }
        if (shown < 0) return 0;
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || player.getId() != id) return 0;
        long now = now();
        float weight = weight(now);
        if (weight <= 0) return 0;
        float[] p = pose(now);
        float steps = Mth.lerp(partial(), walkBefore, walk) * (1 - Math.clamp(p[EmoteRig.REL], 0f, 1f)) * Math.min(1, walkSpeed * 3);
        if (steps > .01f) {
            // the legs walk, the rest goes on dancing
            float reach = 7 * Math.min(1, .35f + walkSpeed);
            for (int side = 0; side < 2; side++) {
                float at = walkAt * .6662f + side * Mth.PI;
                int foot = EmoteRig.LF + side * 3, knee = EmoteRig.LK + side * 3;
                p[foot] = Mth.lerp(steps, p[foot], 2f);
                p[foot + 1] = Mth.lerp(steps, p[foot + 1], Math.max(0, -Mth.sin(at)) * 2.4f);
                p[foot + 2] = Mth.lerp(steps, p[foot + 2], Mth.cos(at) * reach);
                p[knee] = Mth.lerp(steps, p[knee], .1f);
            }
            p[EmoteRig.AIR] *= 1 - steps;
        }
        RIG.solve(p);
        return ease(weight);
    }

    /** Whether this is one of the little dancers of the wheel. */
    public static boolean preview(int id) {
        return id <= PREVIEW && id > PREVIEW - COUNT;
    }

    /** Whether what the player holds is put away. */
    public static boolean emptyHands(int id) {
        if (preview(id)) return true;
        if (shown < 0) return false;
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && player.getId() == id && weight(now()) > .4f;
    }

    /** The hips carry everything else: hops, sways and spins. Space here is in blocks with y up and the back at +z. */
    public static void body(int id, PoseStack pose, float bodyRot, float walkAt, float walkSpeed) {
        float w = solve(id, walkAt, walkSpeed);
        if (w <= 0) return;
        if (!preview(id)) {
            float facing = Mth.rotLerp(partial(), yawBefore, yaw);
            pose.mulPose(A.rotationY(Mth.wrapDegrees(bodyRot - facing) * w * RAD));
        }
        Vector3f hips = RIG.pelvis;
        pose.translate(-hips.x * PIXEL * w, Mth.lerp(w, 12, hips.y) * PIXEL, -hips.z * PIXEL * w);
        pose.mulPose(A.identity().slerp(B.set(-RIG.turn.x, RIG.turn.y, -RIG.turn.z, RIG.turn.w), w));
        pose.translate(0, -12 * PIXEL, 0);
    }

    /** Arms, legs, torso and head. Called after the game has posed the model. */
    public static void limbs(int id, HumanoidModel<?> m, float walkAt, float walkSpeed) {
        float w = solve(id, walkAt, walkSpeed);
        if (w <= 0) return;
        part(m.head, EmoteRig.P_HEAD, w, 0);
        part(m.body, EmoteRig.P_BODY, w, 0);
        part(m.rightArm, EmoteRig.P_RIGHT_ARM, w, EmoteRig.ELBOW);
        part(m.leftArm, EmoteRig.P_LEFT_ARM, w, EmoteRig.ELBOW);
        part(m.rightLeg, EmoteRig.P_RIGHT_LEG, w, EmoteRig.KNEE);
        part(m.leftLeg, EmoteRig.P_LEFT_LEG, w, EmoteRig.KNEE);
    }

    private static void part(ModelPart part, int i, float w, float joint) {
        Vector3f to = RIG.pos[i];
        part.x = Mth.lerp(w, part.x, to.x);
        part.y = Mth.lerp(w, part.y, to.y);
        part.z = Mth.lerp(w, part.z, to.z);
        Quaternionf q = A.rotationZYX(part.zRot, part.yRot, part.xRot).slerp(RIG.rot[i], w);
        float up = Math.clamp(2 * (q.w * q.y - q.x * q.z), -1f, 1f);
        part.yRot = (float) Math.asin(up);
        if (Math.abs(up) < .9999f) {
            part.xRot = (float) Math.atan2(2 * (q.w * q.x + q.y * q.z), 1 - 2 * (q.x * q.x + q.y * q.y));
            part.zRot = (float) Math.atan2(2 * (q.w * q.z + q.x * q.y), 1 - 2 * (q.y * q.y + q.z * q.z));
        } else {
            part.xRot = 0;
            part.zRot = -2 * Math.signum(up) * (float) Math.atan2(q.x, q.w);
        }
        if (joint > 0) ((Bendable) (Object) part).ghostvisuals$bend(RIG.bend[i] * w, joint);
    }

    /** Things on the back that do not hang on the torso by themselves. Space here is the model's own. */
    public static void back(int id, PoseStack pose, float walkAt, float walkSpeed) {
        float w = solve(id, walkAt, walkSpeed);
        if (w <= 0) return;
        Vector3f to = RIG.pos[EmoteRig.P_BODY];
        pose.translate(to.x * w / 16f, to.y * w / 16f, to.z * w / 16f);
        pose.mulPose(A.identity().slerp(RIG.rot[EmoteRig.P_BODY], w));
    }

    /** Moves the neck, counted from the feet in blocks, and the turn of the head along with the dance. */
    public static void head(int id, Vector3f neck, Quaternionf turn) {
        float w = solve(id, 0, 0);
        if (w <= 0) return;
        Quaternionf facing = new Quaternionf().rotationY(-Mth.rotLerp(partial(), yawBefore, yaw) * RAD);
        Vector3f to = RIG.pos[EmoteRig.P_HEAD];
        Quaternionf q = RIG.rot[EmoteRig.P_HEAD];
        Quaternionf world = new Quaternionf(facing).mul(RIG.turn).mul(new Quaternionf(q.x, -q.y, -q.z, q.w));
        Vector3f at = RIG.turn.transform(new Vector3f(to.x, 12 - to.y, -to.z)).add(RIG.pelvis).mul(PIXEL);
        // the hat's own neck sits a little above the joint
        facing.transform(at).add(world.transform(new Vector3f(0, .094f, 0)));
        neck.lerp(at, w);
        turn.slerp(world, w);
    }
}
