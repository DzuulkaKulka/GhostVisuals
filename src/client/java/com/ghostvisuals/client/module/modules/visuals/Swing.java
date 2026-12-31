package com.ghostvisuals.client.module.modules.visuals;

import com.ghostvisuals.client.module.Category;
import com.ghostvisuals.client.module.Module;
import com.ghostvisuals.client.module.setting.BooleanSetting;
import com.ghostvisuals.client.module.setting.ModeSetting;
import com.ghostvisuals.client.module.setting.NumberSetting;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.phys.HitResult;

/** Replaces the first-person swing of the held item. Default: no swing, the item only dips on a hit. */
public final class Swing extends Module {
    private static Swing instance;
    // Configs store the index. Append new entries to preserve saved selections.
    private static final String[] STYLES = {"No swing", "Vanilla", "Spin 360", "Bonk", "Thrust", "Slash", "Flip",
            "Block hit", "Heavy bonk", "Roll 360", "From me", "Chop", "Stab", "Sweep", "Whirl", "Custom", "Down only"};
    private static final int FIRST_KEYFRAME = 7, CUSTOM = 15, DOWN = 16;
    private final ModeSetting style = add(new ModeSetting("Animation", STYLES, 0)
            .listed("No swing", "Vanilla", "Down only", "Spin 360", "Bonk", "Thrust", "Slash", "Flip", "Block hit", "Heavy bonk",
                    "Roll 360", "From me", "Chop", "Stab", "Sweep", "Whirl", "Custom").lineAbove(16));
    private final NumberSetting strength = add(new NumberSetting("Strength", 1f, 0f, 2f, 0.05f).asPercent(1f));
    private final NumberSetting ticks = add(new NumberSetting("Duration", 7f, 4f, 16f, 1f, " ticks"));
    private final BooleanSetting blocks = add(new BooleanSetting("Animate on blocks", false));
    private final BooleanSetting holdPose = add(new BooleanSetting("Keep start pose", false));

    // Custom editor: two poses (start and end) and a bezier curve, as in the Rockstar swing editor.
    private static final String[] AXES = {"Anchor X", "Anchor Y", "Anchor Z", "Move X", "Move Y", "Move Z",
            "Rotate X", "Rotate Y", "Rotate Z"};
    private final NumberSetting[] startPose = new NumberSetting[9];
    private final NumberSetting[] endPose = new NumberSetting[9];
    private final NumberSetting[] curve = new NumberSetting[4];
    private final BooleanSetting back;

    public Swing() {
        super("Swing", "Choose how the item moves when you hit or mine", Category.VISUALS);
        instance = this;
        java.util.function.BooleanSupplier isCustom = () -> style.getIndex() == CUSTOM;
        java.util.function.BooleanSupplier isKey = () -> !isSimple(style.getIndex());
        ticks.showWhen(() -> style.getIndex() > 1);
        holdPose.showWhen(isKey);
        blocks.showWhen(() -> style.getIndex() > 1);
        strength.showWhen(() -> style.getIndex() > 1 && !isCustom.getAsBoolean());
        for (int i = 0; i < 9; i++) startPose[i] = pose("Start " + AXES[i], i, isCustom);
        for (int i = 0; i < 9; i++) endPose[i] = pose("End " + AXES[i], i, isCustom);
        String[] cn = {"Curve x1", "Curve y1", "Curve x2", "Curve y2"};
        float[] cd = {0.4f, 0f, 0.2f, 1f};
        for (int i = 0; i < 4; i++) {
            curve[i] = add(new NumberSetting(cn[i], cd[i], i % 2 == 0 ? 0f : -1f, i % 2 == 0 ? 1f : 2f, 0.01f));
            curve[i].showWhen(isCustom);
        }
        back = add(new BooleanSetting("Swing back", true));
        back.showWhen(isCustom);
        // default custom pose: a simple forward tilt
        startPose[1].set(-0.4f);
        startPose[2].set(-0.65f);
        endPose[1].set(-0.4f);
        endPose[2].set(-0.65f);
        endPose[6].set(-60f);
    }

    /** Styles with their own timing in ease(), always starting from the resting place. */
    private static boolean isSimple(int mode) {
        return mode < FIRST_KEYFRAME || mode == DOWN;
    }

    private NumberSetting pose(String name, int axis, java.util.function.BooleanSupplier shown) {
        boolean rot = axis >= 6;
        float lim = rot ? 360f : axis == 5 ? 3f : 5f;
        NumberSetting n = add(new NumberSetting(name, 0f, -lim, lim, rot ? 5f : 0.05f));
        n.showWhen(shown);
        return n;
    }

    /** One pose: anchor, move, rotate (degrees). Applied as translate(anchor), translate(move), rotate, translate(-anchor). */
    private record Key(float ax, float ay, float az, float mx, float my, float mz, float rx, float ry, float rz) {
        float[] v() { return new float[]{ax, ay, az, mx, my, mz, rx, ry, rz}; }
    }

    private record Preset(float x1, float y1, float x2, float y2, boolean back, Key from, Key to) {}

    private static Preset preset(int mode) {
        Key rest = new Key(0f, -0.4f, -0.65f, 0f, 0f, 0f, 0f, 0f, 0f);
        Key own = new Key(.45f, -.35f, -.7f, 0f, 0f, 0f, 0f, 0f, 0f); // pivot near where the hand holds the item
        // the exact spot vanilla puts the item at
        Key grip = new Key(.56f, -.52f, -.72f, 0f, 0f, 0f, 0f, 0f, 0f);
        return switch (mode) {
            // 2 to 6 and DOWN have their own timing in ease()
            case 2 -> simple(grip, new Key(.56f, -.52f, -.72f, 0f, 0f, 0f, -360f, 0f, 0f));
            case 3 -> simple(grip, new Key(.56f, -.52f, -.72f, 0f, -.22f, -.40f, -75f, 0f, 0f));
            case 4 -> simple(grip, new Key(.56f, -.52f, -.72f, 0f, .02f, -.65f, -8f, 0f, 0f));
            case 5 -> simple(grip, new Key(.56f, -.52f, -.72f, -.15f, -.12f, 0f, 29.8f, -19.2f, 60.2f));
            case 6 -> simple(grip, new Key(.56f, -.52f, -.72f, 0f, 0f, 0f, 0f, 0f, 360f));
            case 7 -> new Preset(.5f, 1f, .5f, 0f, true,
                    new Key(0f, -.05f, -.7f, 1.05f, -.7f, -1.1f, -120f, -135f, -60f),
                    new Key(0f, -.05f, -.7f, 1.05f, -.7f, -1.1f, -120f, -180f, -60f));
            case 8 -> new Preset(.40131578f, .53543305f, 0f, -.24409449f, true, rest,
                    new Key(0f, -.4f, -.65f, 0f, 0f, 0f, -45f, 0f, 0f));
            case 9 -> new Preset(.43421054f, .61417323f, .04605263f, -.26771653f, false, rest,
                    new Key(0f, -.4f, -.65f, 0f, 0f, 0f, -360f, 0f, 0f));
            case 10 -> new Preset(.42105263f, .87401575f, .3881579f, -.4566929f, true,
                    new Key(0f, 0f, -1.1f, .2f, 0f, -.1f, -135f, 45f, 60f),
                    new Key(0f, 0f, -1.1f, .2f, 0f, -.3f, -180f, 45f, 60f));
            case 11 -> new Preset(.3f, 0f, .2f, 1f, true, own, // chop: down from the upper right
                    new Key(.45f, -.35f, -.7f, -.2f, -.1f, -.2f, -65f, 20f, 30f));
            case 12 -> new Preset(.2f, .8f, .3f, 1f, true, rest, // stab: straight forward
                    new Key(0f, -.4f, -.65f, 0f, .05f, -.85f, -12f, 0f, 0f));
            case 13 -> new Preset(.3f, 0f, .3f, 1f, true, own, // sweep: wide arc to the left
                    new Key(.45f, -.35f, -.7f, -.35f, -.05f, -.1f, 5f, 55f, -40f));
            case 14 -> new Preset(.4f, .6f, .1f, -.2f, false, own, // whirl: full turn around the hand
                    new Key(.45f, -.35f, -.7f, 0f, 0f, 0f, 0f, 0f, 360f));
            case DOWN -> simple(grip, new Key(.56f, -.52f, -.72f, 0f, -.34f, 0f, 0f, 0f, 0f)); // straight down and up, never forward
            default -> null;
        };
    }

    private static Preset simple(Key from, Key to) {
        return new Preset(0f, 0f, 1f, 1f, false, from, to);
    }

    /** How far a swing of a simple style is at this moment: there and back, or once around. */
    private static float ease(int mode, float t) {
        return switch (mode) {
            case 2, 6 -> smooth((float) Math.pow(t, .75));
            case 3 -> t < .3f ? smooth(t / .3f) : 1f - smooth((t - .3f) / .7f); // slams down, then recovers
            default -> (float) Math.sin(Math.PI * smooth((float) Math.pow(t, .6))); // quick out, soft return
        };
    }

    private Preset customPreset() {
        float[] a = new float[9], b = new float[9];
        for (int i = 0; i < 9; i++) {
            a[i] = startPose[i].get();
            b[i] = endPose[i].get();
        }
        return new Preset(curve[0].get(), curve[1].get(), curve[2].get(), curve[3].get(), back.get(),
                new Key(a[0], a[1], a[2], a[3], a[4], a[5], a[6], a[7], a[8]),
                new Key(b[0], b[1], b[2], b[3], b[4], b[5], b[6], b[7], b[8]));
    }

    private static float bezier(float x1, float y1, float x2, float y2, float x) {
        if (x <= 0f) return 0f;
        if (x >= 1f) return 1f;
        float lo = 0f, hi = 1f;
        for (int i = 0; i < 16; i++) {
            float m = (lo + hi) * .5f, u = 1f - m;
            if (3*x1*m*u*u + 3*x2*m*m*u + m*m*m < x) lo = m;
            else hi = m;
        }
        float t = (lo + hi) * .5f;
        return 3 * y1 * t * (1 - t) * (1 - t) + 3 * y2 * t * t * (1 - t) + t * t * t;
    }

    private double began = -100, lastFrame = -100;
    private float previous;
    private int lastMode = -1;
    private boolean queued;
    // the pose on screen, and the one a restarted swing blends out of
    private final float[] shown = new float[9];
    private final float[] blendFrom = new float[9];
    private double blendBegan = -100;

    // Let long swings finish even when vanilla progress resets. Buffer at most one hit.
    private float phase(double now, float attack, int mode, boolean allowed) {
        float duration = ticks.get();
        if (mode != lastMode || now < lastFrame || now - lastFrame > 10) {
            began = now - duration;
            previous = 0;
            queued = false;
            blendBegan = -100;
            java.util.Arrays.fill(shown, 0f);
        }
        boolean start = attack > 0 && (previous == 0 || attack < previous - .01f);
        previous = attack;
        lastFrame = now;
        lastMode = mode;
        if (start && allowed) queued = true;
        // a new hit may cut in once the last swing is mostly done, so fast clicking stays in step
        if (now - began >= duration * 0.65f && queued) {
            // only an unfinished swing has to be blended out of: from rest the hit answers at once
            System.arraycopy(shown, 0, blendFrom, 0, 9);
            blendBegan = now - began < duration ? now : -100;
            began = now;
            queued = false;
        }
        return Math.clamp((float)((now - began) / duration), 0f, 1f);
    }

    /** Camera-space pose for the main hand. Called before the hand is moved to its resting place. */
    public static void keyframe(PoseStack pose, float attack, net.minecraft.world.InteractionHand hand) {
        if (instance == null || !instance.isEnabled()) return;
        int mode = instance.style.getIndex();
        if (mode < 2 || hand != net.minecraft.world.InteractionHand.MAIN_HAND) return;
        Preset p = mode == CUSTOM ? instance.customPreset() : preset(mode);
        if (p == null) return;
        Minecraft mc = Minecraft.getInstance();
        boolean onBlock = mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK;
        if (keepsVanilla(mc.player) || mc.player.isUsingItem()) {
            instance.lastMode = -1;
            return;
        }
        double now = (double)mc.player.tickCount + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        float done = instance.phase(now, attack, mode, !onBlock || instance.blocks.get());
        boolean simple = isSimple(mode);
        boolean hold = instance.holdPose.get() && !simple;
        if (done >= 1f && !hold) {
            java.util.Arrays.fill(instance.shown, 0f);
            return;
        }
        boolean loop = mode == 2 || mode == 6 || mode == 9 || mode == 14;
        boolean custom = mode == CUSTOM;
        float e = simple ? ease(mode, done) : bezier(p.x1, p.y1, p.x2, p.y2, done);
        if (p.back) e = (float)Math.sin(Math.PI * smooth(e));
        if (loop) {
            float speed = Math.max(.001f, instance.strength.get());
            e = smooth(done / (done + (1f - done) / speed));
        }
        float k = custom || loop ? 1f : instance.strength.get();
        float envelope = hold || simple ? 1f : smooth(done / .18f) * smooth((1f - done) / .22f);
        if (custom && !p.back) e *= smooth((1f - done) / .18f);
        float[] a = p.from.v(), b = p.to.v(), v = new float[9];
        for (int i = 0; i < 9; i++) {
            float value = a[i] + (b[i] - a[i]) * e * k;
            v[i] = i < 3 || loop ? value : value * envelope;
        }
        if (mode == 6) { // the flip dips a little on its way round
            float dip = .08f * (float) Math.sin(Math.PI * done) * instance.strength.get();
            v[4] -= dip;
            v[5] -= dip;
        }
        float blend = smooth((float) (now - instance.blendBegan) / 2f);
        if (blend < 1f) {
            for (int i = 0; i < 9; i++) {
                float from = instance.blendFrom[i];
                // take the short way round, never unwind a full turn
                if (i >= 6) from -= 360f * Math.round((from - v[i]) / 360f);
                v[i] = from + (v[i] - from) * blend;
            }
        }
        System.arraycopy(v, 0, instance.shown, 0, 9);
        float side = mc.options.mainHand().get() == HumanoidArm.LEFT ? -1f : 1f;
        pose.translate(v[0] * side, v[1], v[2]);
        pose.translate(v[3] * side, v[4], v[5]);
        pose.mulPose(new org.joml.Quaternionf().rotationXYZ((float) Math.toRadians(v[6]),
                (float) Math.toRadians(v[7] * side), (float) Math.toRadians(v[8] * side)));
        pose.translate(-v[0] * side, -v[1], -v[2]);
    }

    public static boolean custom() {
        return instance != null && instance.isEnabled() && instance.style.getIndex() != 1;
    }

    /** A bare hand and a map are drawn in their own way and keep the vanilla swing. */
    private static boolean keepsVanilla(net.minecraft.world.entity.player.Player player) {
        return player == null || player.getMainHandItem().isEmpty()
                || player.getMainHandItem().has(net.minecraft.core.component.DataComponents.MAP_ID);
    }

    /** The attack progress vanilla gets to see: none while keyframe() moves the item. */
    public static float vanillaAttack(float attack, net.minecraft.world.InteractionHand hand) {
        if (!custom() || hand != net.minecraft.world.InteractionHand.MAIN_HAND) return attack;
        return keepsVanilla(Minecraft.getInstance().player) ? attack : 0f;
    }

    /** Whether the vanilla swing of the item in this arm is left out. The other hand keeps it, unless there is no swing at all. */
    public static boolean replaces(HumanoidArm arm) {
        return custom() && (instance.style.getIndex() == 0 || arm == Minecraft.getInstance().options.mainHand().get());
    }

    private static float smooth(float x) {
        x = Math.max(0f, Math.min(1f, x));
        return x * x * (3f - 2f * x);
    }
}
