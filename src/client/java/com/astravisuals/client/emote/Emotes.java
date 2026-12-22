package com.astravisuals.client.emote;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Dances for your own player. They only change how your game draws you: nothing is sent to the server,
 * so other players do not see them.
 */
public final class Emotes {

    public static final String[] NAMES = {"Dab", "Griddy", "Floss", "Take the L", "Wave", "Zen", "Helicopter", "Cheer"};
    private static final int DAB = 0, GRIDDY = 1, FLOSS = 2, L = 3, WAVE = 4, ZEN = 5, HELICOPTER = 6, CHEER = 7;
    private static final float PI = (float) Math.PI;

    private static int current = -1;
    private static long started;
    private static Vec3 spot;
    private static CameraType cameraBefore;

    private Emotes() {}

    public static boolean playing() {
        return current >= 0;
    }

    public static void play(int emote) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || emote < 0 || emote >= NAMES.length) return;
        if (current < 0 && mc.options.getCameraType().isFirstPerson()) {
            cameraBefore = mc.options.getCameraType();
            mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        }
        current = emote;
        started = System.currentTimeMillis();
        spot = player.position();
    }

    public static void stop() {
        if (current < 0) return;
        current = -1;
        Minecraft mc = Minecraft.getInstance();
        // give the old view back, unless the player already changed it by hand
        if (cameraBefore != null && mc.options.getCameraType() == CameraType.THIRD_PERSON_FRONT) {
            mc.options.setCameraType(cameraBefore);
        }
        cameraBefore = null;
    }

    /** Moving, fighting or getting hit ends the dance. */
    public static void tick(Minecraft mc) {
        if (current < 0) return;
        LocalPlayer player = mc.player;
        if (player == null || !player.isAlive()) {
            stop();
            return;
        }
        double dx = player.getX() - spot.x, dz = player.getZ() - spot.z;
        if (dx * dx + dz * dz > 0.02 || Math.abs(player.getY() - spot.y) > 0.4 || player.isShiftKeyDown()
                || player.swinging || player.hurtTime > 0 || player.isUsingItem() || player.isPassenger()) {
            stop();
        }
    }

    private static boolean dancing(int entityId) {
        LocalPlayer player = Minecraft.getInstance().player;
        return current >= 0 && player != null && player.getId() == entityId;
    }

    private static float seconds() {
        return (System.currentTimeMillis() - started) / 1000f;
    }

    private static float ease(float x) {
        x = Math.max(0, Math.min(1, x));
        return x * x * (3 - 2 * x);
    }

    private static float sin(float x) {
        return (float) Math.sin(x);
    }

    /** The whole body: hops, sways and spins. Space here is in blocks with y up. */
    public static void body(int entityId, PoseStack pose) {
        if (!dancing(entityId)) return;
        float t = seconds(), in = ease(t / 0.25f);
        switch (current) {
            case DAB -> pose.mulPose(Axis.ZP.rotationDegrees(-6f * dab(t)));
            case GRIDDY -> pose.translate(0, Math.abs(sin(t * PI * 2.4f)) * 0.14f * in, 0);
            case FLOSS -> pose.translate(sin(t * PI * 2.6f) * 0.11f * in, 0, 0);
            case L -> pose.translate(0, Math.abs(sin(t * PI * 2.2f)) * 0.18f * in, 0);
            case WAVE -> pose.mulPose(Axis.ZP.rotationDegrees(sin(t * 4f) * 3f * in));
            case ZEN -> pose.translate(0, (-0.2f + sin(t * 2f) * 0.07f) * in, 0);
            case HELICOPTER -> {
                pose.translate(0, (0.45f + sin(t * 3f) * 0.08f) * ease(t / 0.8f), 0);
                pose.mulPose(Axis.YP.rotationDegrees(t * ease(t / 1.5f) * 620f));
            }
            case CHEER -> pose.translate(0, Math.abs(sin(t * PI * 2f)) * 0.3f * in, 0);
            default -> { }
        }
    }

    /** 0..1: snaps in, holds, lets go, then dabs again. */
    private static float dab(float t) {
        float p = t % 1.8f;
        if (p < 0.18f) return ease(p / 0.18f) * 1.08f;
        if (p < 1.3f) return 1f;
        return 1f - ease((p - 1.3f) / 0.4f);
    }

    /** Arms, legs and head. Called after the game has posed the model. */
    public static void limbs(int entityId, HumanoidModel<?> m) {
        if (!dancing(entityId)) return;
        float t = seconds(), in = ease(t / 0.25f);
        // start from a neutral stand so the walk and idle motion do not fight the dance
        float[] ra = {0, 0, 0}, la = {0, 0, 0}, rl = {0, 0, 0}, ll = {0, 0, 0};
        float headX = m.head.xRot, headY = m.head.yRot, headZ = 0, bodyX = 0;
        switch (current) {
            case DAB -> {
                float d = dab(t);
                ra = new float[]{-0.9f * d, -0.35f * d, -1.95f * d};
                la = new float[]{-0.2f * d, 0, -1.9f * d};
                headX = 0.55f * d;
                headY = -0.45f * d;
                headZ = -0.2f * d;
                rl = new float[]{0, 0, 0.12f * d};
                ll = new float[]{0, 0, -0.12f * d};
            }
            case GRIDDY -> {
                float beat = t * PI * 2.4f;
                float right = Math.max(0, sin(beat)), left = Math.max(0, -sin(beat));
                rl = new float[]{-0.75f * right + 0.15f * left, 0, 0.06f};
                ll = new float[]{-0.75f * left + 0.15f * right, 0, -0.06f};
                if (t % 3.3f > 2.2f) { // the goggles
                    ra = new float[]{-2.05f, -0.55f, 0.1f};
                    la = new float[]{-2.05f, 0.55f, -0.1f};
                    headX = -0.1f;
                } else {
                    float swing = sin(beat * 0.5f * 2f);
                    ra = new float[]{-0.35f + swing * 1.1f, 0, 0.22f};
                    la = new float[]{-0.35f + swing * 1.1f, 0, -0.22f};
                    bodyX = 0.14f;
                }
            }
            case FLOSS -> {
                float beat = t * PI * 2.6f;
                float side = sin(beat);
                // every other swing the arms pass behind the body instead of in front
                float front = sin(beat * 0.5f) > 0 ? -1f : 1f;
                ra = new float[]{0.42f * front, 0, side * 0.85f + 0.12f};
                la = new float[]{0.42f * front, 0, side * 0.85f - 0.12f};
                rl = new float[]{0, 0, -side * 0.14f + 0.05f};
                ll = new float[]{0, 0, -side * 0.14f - 0.05f};
                headZ = -side * 0.08f;
            }
            case L -> {
                float beat = t * PI * 2.2f;
                ra = new float[]{-2.35f, -0.62f, 0};
                la = new float[]{0.2f, 0, -0.55f + sin(beat * 2f) * 0.1f};
                rl = new float[]{0, 0, Math.max(0, sin(beat)) * 0.75f};
                ll = new float[]{0, 0, -Math.max(0, -sin(beat)) * 0.75f};
                headZ = sin(beat) * 0.1f;
            }
            case WAVE -> {
                ra = new float[]{-0.15f, 0, 2.55f + sin(t * 9f) * 0.35f};
                la = new float[]{0, 0, -0.08f};
                headZ = 0.1f;
            }
            case ZEN -> {
                ra = new float[]{-0.75f, 0, 0.32f};
                la = new float[]{-0.75f, 0, -0.32f};
                rl = new float[]{-1.5f, 0.55f, 0};
                ll = new float[]{-1.5f, -0.55f, 0};
                headX = 0.12f;
                headY = 0;
            }
            case HELICOPTER -> {
                ra = new float[]{0, 0, 1.57f};
                la = new float[]{0, 0, -1.57f};
                rl = new float[]{0, 0, 0.18f};
                ll = new float[]{0, 0, -0.18f};
            }
            case CHEER -> {
                float pump = sin(t * PI * 4f) * 0.35f;
                ra = new float[]{-0.2f, 0, 2.6f + pump};
                la = new float[]{-0.2f, 0, -2.6f - pump};
                float open = Math.abs(sin(t * PI * 2f)) * 0.3f;
                rl = new float[]{0, 0, open};
                ll = new float[]{0, 0, -open};
                headX = -0.25f;
            }
            default -> { }
        }
        set(m.rightArm, ra, in);
        set(m.leftArm, la, in);
        set(m.rightLeg, rl, in);
        set(m.leftLeg, ll, in);
        m.body.xRot = bodyX * in;
        m.body.yRot = 0;
        m.head.xRot = headX;
        m.head.yRot = headY;
        m.head.zRot = headZ * in;
        m.hat.xRot = m.head.xRot;
        m.hat.yRot = m.head.yRot;
        m.hat.zRot = m.head.zRot;
    }

    private static void set(net.minecraft.client.model.geom.ModelPart part, float[] r, float in) {
        part.xRot += (r[0] - part.xRot) * in;
        part.yRot += (r[1] - part.yRot) * in;
        part.zRot += (r[2] - part.zRot) * in;
    }
}
