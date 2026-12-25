package com.astravisuals.client.module.modules.visuals;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * A dead body that goes limp: points held together by sticks, with elbows and knees, thrown into the
 * air, falling and colliding with blocks. It has no bounce: once it touches the ground it only slumps
 * and slides to a stop. The skin and armour are drawn over the sticks.
 */
final class Ragdoll {

    private static final float PIXEL = 0.9375f / 16f;
    private static final double GRAVITY = 0.055;
    /** Physics steps per tick and stick passes per step: small steps keep the body from springing. */
    private static final int SUBSTEPS = 3, PASSES = 6;

    private static final int HEAD = 0, SHOULDER_R = 1, SHOULDER_L = 2, HIP_R = 3, HIP_L = 4,
            HAND_R = 5, HAND_L = 6, FOOT_R = 7, FOOT_L = 8, CHEST = 9,
            ELBOW_R = 10, ELBOW_L = 11, KNEE_R = 12, KNEE_L = 13, COUNT = 14;

    /** Model pixels, standing and facing +z; the player's right is -x. */
    private static final float[][] REST = {
            {0, 28, 0}, {-6, 22, 0}, {6, 22, 0}, {-2, 12, 0}, {2, 12, 0},
            {-6, 12, 0}, {6, 12, 0}, {-2, 2, 0}, {2, 2, 0}, {0, 18, 3},
            {-6, 18, 0}, {6, 18, 0}, {-2, 6, 0}, {2, 6, 0}};

    private record Stick(int a, int b, double length, boolean onlyPush) {
    }

    private record Skinned(Identifier texture, int color, float grow, int height) {
    }

    private final Vec3[] now = new Vec3[COUNT], before = new Vec3[COUNT], shown = new Vec3[COUNT];
    private final double[] radius = new double[COUNT];
    private final List<Stick> sticks = new ArrayList<>();
    private final Identifier skin;
    private final boolean slim;
    private final Skinned[] head, chest, legs, boots;
    private boolean landed, asleep;

    Ragdoll(Vec3 feet, float yaw, PlayerSkin playerSkin, ItemStack helmet, ItemStack chestplate, ItemStack leggings,
            ItemStack shoes, Vec3 away, double force, double height) {
        skin = playerSkin.body().texturePath();
        slim = playerSkin.model() == PlayerModelType.SLIM;
        head = armor(helmet, "humanoid", 1f);
        chest = armor(chestplate, "humanoid", 1f);
        legs = armor(leggings, "humanoid_leggings", 0.5f);
        boots = armor(shoes, "humanoid", 1f);

        double sin = Math.sin(Math.toRadians(yaw)), cos = Math.cos(Math.toRadians(yaw));
        for (int i = 0; i < COUNT; i++) {
            float[] p = REST[i];
            now[i] = feet.add((p[0] * cos - p[2] * sin) * PIXEL, p[1] * PIXEL, (p[0] * sin + p[2] * cos) * PIXEL);
            radius[i] = (i == HEAD ? 3.6 : i == CHEST ? 0.5 : 2) * PIXEL;
        }
        // straight up, a bit away from the killer, and tumbling: the higher a point, the harder it is thrown back
        double spin = (0.0045 + Math.random() * 0.004) * (force > 0.3 ? 2.2 : 1);
        for (int i = 0; i < COUNT; i++) {
            double side = (Math.random() - 0.5) * 0.09;
            Vec3 push = away.scale(force + spin * (REST[i][1] - 14));
            double rise = height + (Math.random() - 0.5) * 0.08;
            before[i] = now[i].subtract((push.x + side) / SUBSTEPS, rise / SUBSTEPS, (push.z - side) / SUBSTEPS);
            shown[i] = now[i];
        }

        int[] torso = {SHOULDER_R, SHOULDER_L, HIP_R, HIP_L, CHEST};
        for (int i = 0; i < torso.length; i++) {
            for (int j = i + 1; j < torso.length; j++) stick(torso[i], torso[j], false);
        }
        stick(HEAD, SHOULDER_R, false);
        stick(HEAD, SHOULDER_L, false);
        stick(HEAD, CHEST, false);
        stick(SHOULDER_R, ELBOW_R, false);
        stick(ELBOW_R, HAND_R, false);
        stick(SHOULDER_L, ELBOW_L, false);
        stick(ELBOW_L, HAND_L, false);
        stick(HIP_R, KNEE_R, false);
        stick(KNEE_R, FOOT_R, false);
        stick(HIP_L, KNEE_L, false);
        stick(KNEE_L, FOOT_L, false);
        // joints only bend so far, and limbs must not fold through the body or each other
        atLeast(SHOULDER_R, HAND_R, 6);
        atLeast(SHOULDER_L, HAND_L, 6);
        atLeast(HIP_R, FOOT_R, 6);
        atLeast(HIP_L, FOOT_L, 6);
        atLeast(HAND_R, SHOULDER_L, 9);
        atLeast(HAND_L, SHOULDER_R, 9);
        atLeast(HAND_R, HIP_R, 4);
        atLeast(HAND_L, HIP_L, 4);
        atLeast(KNEE_R, KNEE_L, 4);
        atLeast(FOOT_R, FOOT_L, 4);
        atLeast(KNEE_R, SHOULDER_R, 9);
        atLeast(KNEE_L, SHOULDER_L, 9);
        atLeast(HEAD, HIP_R, 13);
        atLeast(HEAD, HIP_L, 13);
    }

    private void stick(int a, int b, boolean onlyPush) {
        sticks.add(new Stick(a, b, distance(REST[a], REST[b]) * PIXEL, onlyPush));
    }

    private void atLeast(int a, int b, float pixels) {
        sticks.add(new Stick(a, b, pixels * PIXEL, true));
    }

    private static double distance(float[] a, float[] b) {
        return Math.sqrt((a[0] - b[0]) * (a[0] - b[0]) + (a[1] - b[1]) * (a[1] - b[1]) + (a[2] - b[2]) * (a[2] - b[2]));
    }

    Vec3 middle() {
        return now[SHOULDER_R].add(now[HIP_L]).scale(0.5);
    }

    /** @return true on the tick the body first slams into the ground */
    boolean tick(ClientLevel level) {
        System.arraycopy(now, 0, shown, 0, COUNT);
        if (asleep) return false;
        boolean hit = false;
        for (int step = 0; step < SUBSTEPS; step++) hit |= step(level);
        if (landed) {
            double fastest = 0;
            for (int i = 0; i < COUNT; i++) fastest = Math.max(fastest, now[i].distanceToSqr(shown[i]));
            asleep = fastest < 0.006 * 0.006;
        }
        return hit;
    }

    private boolean step(ClientLevel level) {
        boolean[] touching = new boolean[COUNT];
        double impact = 0;
        for (int i = 0; i < COUNT; i++) {
            Vec3 velocity = now[i].subtract(before[i]).scale(0.995).add(0, -GRAVITY / (SUBSTEPS * SUBSTEPS), 0);
            before[i] = now[i];
            now[i] = move(level, i, now[i], velocity, touching);
            if (touching[i]) impact = Math.min(impact, velocity.y);
        }
        Vec3[] free = now.clone();
        for (int pass = 0; pass < PASSES; pass++) {
            for (Stick s : sticks) {
                Vec3 between = now[s.b].subtract(now[s.a]);
                double length = between.length();
                if (length < 1e-6 || s.onlyPush && length >= s.length) continue;
                Vec3 fix = between.scale((length - s.length) / length * 0.5);
                now[s.a] = now[s.a].add(fix);
                now[s.b] = now[s.b].subtract(fix);
            }
            bendJoints();
            // the sticks may have dragged a point into a block: walk it there from where it was still free
            for (int i = 0; i < COUNT; i++) {
                now[i] = move(level, i, free[i], now[i].subtract(free[i]), touching);
                free[i] = now[i];
            }
        }
        boolean first = false;
        for (int i = 0; i < COUNT; i++) {
            if (!touching[i]) continue;
            if (!landed) first = true;
            landed = true;
            // the ground takes the fall and drags: no bounce, little sliding
            Vec3 v = now[i].subtract(before[i]);
            before[i] = now[i].subtract(v.x * 0.7, Math.min(0, v.y), v.z * 0.7);
        }
        if (landed) settle();
        return first && impact * SUBSTEPS < -0.25;
    }

    /** A dead body does not spring back: nothing flies up after the fall, and wobbling dies out. */
    private void settle() {
        Vec3 mean = Vec3.ZERO;
        for (int i = 0; i < COUNT; i++) mean = mean.add(now[i].subtract(before[i]));
        mean = mean.scale(1.0 / COUNT);
        for (int i = 0; i < COUNT; i++) {
            Vec3 v = now[i].subtract(before[i]);
            v = v.add(mean.subtract(v).scale(0.05)).scale(0.985);
            if (v.y > 0.004) v = new Vec3(v.x, 0.004, v.z);
            before[i] = now[i].subtract(v);
        }
    }

    /** Knees only bend backwards (the knee leads), elbows the other way round. */
    private void bendJoints() {
        Vec3 up = now[SHOULDER_R].add(now[SHOULDER_L]).subtract(now[HIP_R]).subtract(now[HIP_L]);
        Vec3 right = now[SHOULDER_L].subtract(now[SHOULDER_R]);
        Vec3 front = right.cross(up);
        if (front.lengthSqr() < 1e-6) return;
        front = front.normalize();
        bend(KNEE_R, HIP_R, FOOT_R, front);
        bend(KNEE_L, HIP_L, FOOT_L, front);
        bend(ELBOW_R, SHOULDER_R, HAND_R, front.scale(-1));
        bend(ELBOW_L, SHOULDER_L, HAND_L, front.scale(-1));
    }

    private void bend(int joint, int a, int b, Vec3 towards) {
        double wrong = now[joint].subtract(now[a].add(now[b]).scale(0.5)).dot(towards);
        if (wrong >= 0) return;
        Vec3 fix = towards.scale(-wrong * 0.3);
        now[joint] = now[joint].add(fix);
        now[a] = now[a].subtract(fix.scale(0.5));
        now[b] = now[b].subtract(fix.scale(0.5));
    }

    /** Moves a point as far as blocks allow, right up to the surface; {@code touching} marks what rests on one. */
    private Vec3 move(ClientLevel level, int i, Vec3 from, Vec3 by, boolean[] touching) {
        if (by.lengthSqr() < 1e-12) return from;
        double r = radius[i], x = from.x, y = from.y, z = from.z;
        if (!free(level, x, y, z, r)) return from.add(by); // started inside a block: let it out
        if (free(level, x, y + by.y, z, r)) {
            y += by.y;
        } else {
            double part = 0.5;
            for (int n = 0; n < 5; n++, part /= 2) {
                if (free(level, x, y + by.y * part, z, r)) y += by.y * part;
            }
            if (by.y < 0) touching[i] = true;
        }
        if (free(level, x + by.x, y, z, r)) x += by.x;
        if (free(level, x, y, z + by.z, r)) z += by.z;
        return new Vec3(x, y, z);
    }

    private static boolean free(ClientLevel level, double x, double y, double z, double r) {
        return level.noCollision(new AABB(x - r, y - r, z - r, x + r, y + r, z + r));
    }

    void render(LevelRenderContext ctx, float partial, float alpha) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || alpha < 0.01f) return;
        Vec3[] p = new Vec3[COUNT];
        for (int i = 0; i < COUNT; i++) p[i] = shown[i].lerp(now[i], partial);
        Vec3 origin = p[SHOULDER_R].add(p[SHOULDER_L]).scale(0.5);
        BlockPos pos = BlockPos.containing(origin.x, origin.y + 0.2, origin.z);
        int light = mc.level.getBrightness(LightLayer.BLOCK, pos) << 4 | mc.level.getBrightness(LightLayer.SKY, pos) << 20;

        Vec3 up = origin.subtract(p[HIP_R].add(p[HIP_L]).scale(0.5)).normalize();
        Vec3 x = square(p[SHOULDER_L].subtract(p[SHOULDER_R]).add(p[HIP_L].subtract(p[HIP_R])), up, new Vec3(1, 0, 0));
        Vec3 z = x.cross(up).normalize();

        Vec3 camera = mc.gameRenderer.mainCamera().position();
        var pose = ctx.poseStack();
        pose.pushPose();
        pose.translate(origin.x - camera.x, origin.y - camera.y, origin.z - camera.z);

        Frame torso = new Frame(Vec3.ZERO, x, up, z, light, alpha);
        part(ctx, torso, -4, -10, -2, 8, 12, 4, 0, 12, 16, 16, 16, 32, false, chest, legs);

        Vec3 neck = up.scale(2 * PIXEL);
        Vec3 headUp = p[HEAD].subtract(origin).subtract(neck).normalize();
        Vec3 headZ = square(z, headUp, up);
        part(ctx, new Frame(neck, headUp.cross(headZ), headUp, headZ, light, alpha),
                -4, 0, -4, 8, 8, 8, 0, 8, 0, 0, 32, 0, false, head, null);

        int arm = slim ? 3 : 4;
        // upper half then lower half: rows 0-5 and 6-11 of the limb's texture
        Frame upperR = segment(p, origin, SHOULDER_R, ELBOW_R, z, up, light, alpha);
        Frame lowerR = segment(p, origin, ELBOW_R, HAND_R, z, up, light, alpha);
        Frame upperL = segment(p, origin, SHOULDER_L, ELBOW_L, z, up, light, alpha);
        Frame lowerL = segment(p, origin, ELBOW_L, HAND_L, z, up, light, alpha);
        part(ctx, upperR, -arm / 2f, -4, -2, arm, 6, 4, 0, 12, 40, 16, 40, 32, false, chest, null);
        part(ctx, lowerR, -arm / 2f, -6, -2, arm, 6, 4, 6, 12, 40, 16, 40, 32, false, chest, null);
        part(ctx, upperL, -arm / 2f, -4, -2, arm, 6, 4, 0, 12, 32, 48, 48, 48, true, chest, null);
        part(ctx, lowerL, -arm / 2f, -6, -2, arm, 6, 4, 6, 12, 32, 48, 48, 48, true, chest, null);

        part(ctx, segment(p, origin, HIP_R, KNEE_R, z, up, light, alpha), -2, -6, -2, 4, 6, 4, 0, 12, 0, 16, 0, 32, false, legs, boots);
        part(ctx, segment(p, origin, KNEE_R, FOOT_R, z, up, light, alpha), -2, -6, -2, 4, 6, 4, 6, 12, 0, 16, 0, 32, false, legs, boots);
        part(ctx, segment(p, origin, HIP_L, KNEE_L, z, up, light, alpha), -2, -6, -2, 4, 6, 4, 0, 12, 16, 48, 0, 48, true, legs, boots);
        part(ctx, segment(p, origin, KNEE_L, FOOT_L, z, up, light, alpha), -2, -6, -2, 4, 6, 4, 6, 12, 16, 48, 0, 48, true, legs, boots);
        pose.popPose();
    }

    /** {@code wanted} turned to be square to {@code axis}. */
    private static Vec3 square(Vec3 wanted, Vec3 axis, Vec3 spare) {
        Vec3 v = wanted.subtract(axis.scale(wanted.dot(axis)));
        if (v.lengthSqr() < 1e-4) v = spare.subtract(axis.scale(spare.dot(axis)));
        return v.normalize();
    }

    private record Frame(Vec3 at, Vec3 x, Vec3 y, Vec3 z, int light, float alpha) {
    }

    /** Half an arm or leg, hanging from one joint towards the next. */
    private static Frame segment(Vec3[] p, Vec3 origin, int joint, int end, Vec3 torsoZ, Vec3 torsoUp, int light, float alpha) {
        Vec3 y = p[joint].subtract(p[end]).normalize();
        Vec3 z = square(torsoZ, y, torsoUp);
        return new Frame(p[joint].subtract(origin), y.cross(z), y, z, light, alpha);
    }

    /** {@code skip} is how many texture rows of the whole part lie above this piece, {@code whole} its full height. */
    private void part(LevelRenderContext ctx, Frame f, float x0, float y0, float z0, int w, int h, int d, int skip, int whole,
                      int u, int v, int outerU, int outerV, boolean left, Skinned[] first, Skinned[] second) {
        box(ctx, f, skin, x0, y0, z0, w, h, d, w, h, d, skip, whole, 0, u, v, 64, 64, false, 0xFFFFFF);
        box(ctx, f, skin, x0, y0, z0, w, h, d, w, h, d, skip, whole, 0.25f, outerU, outerV, 64, 64, false, 0xFFFFFF);
        // armour textures hold one arm and one leg; the left ones are mirrored
        int au = w == 8 && d == 8 ? 0 : w == 8 ? 16 : u == 40 || u == 32 ? 40 : 0;
        int av = w == 8 && d == 8 ? 0 : 16;
        int aw = au == 40 ? 4 : w;
        for (Skinned[] worn : new Skinned[][]{second, first}) {
            if (worn == null) continue;
            for (Skinned layer : worn) {
                box(ctx, f, layer.texture, x0, y0, z0, w, h, d, aw, h, d, skip, whole, layer.grow, au, av, 64,
                        layer.height, left, layer.color);
            }
        }
    }

    private static Skinned[] armor(ItemStack stack, String kind, float grow) {
        var worn = stack.get(DataComponents.EQUIPPABLE);
        if (worn == null || worn.assetId().isEmpty()) return null;
        Identifier asset = worn.assetId().get().identifier();
        Identifier texture = Identifier.fromNamespaceAndPath(asset.getNamespace(),
                "textures/entity/equipment/" + kind + "/" + asset.getPath() + ".png");
        if (Minecraft.getInstance().getResourceManager().getResource(texture).isEmpty()) return null;
        int color = 0xFFFFFF;
        if (asset.getPath().equals("leather")) color = DyedItemColor.getOrDefault(stack, 0xFFA06540) & 0xFFFFFF;
        return new Skinned[]{new Skinned(texture, color, grow, 32)};
    }

    /** A box in the frame's axes, textured the way player models lay out their faces. Sizes are in model pixels. */
    private static void box(LevelRenderContext ctx, Frame f, Identifier texture, float x0, float y0, float z0,
                            float w, float h, float d, int tw, int th, int td, int skip, int whole, float grow, int u, int v,
                            int sheetW, int sheetH, boolean mirror, int rgb) {
        float ax = x0 - grow, az = z0 - grow, bx = x0 + w + grow, bz = z0 + d + grow;
        // the two halves of a limb must not puff out into each other at the joint
        float ay = y0 - (skip + th >= whole ? grow : 0), by = y0 + h + (skip == 0 ? grow : 0);
        if (mirror) {
            float swap = ax;
            ax = bx;
            bx = swap;
        }
        float l = ax, r = bx;
        // corners: top left, bottom left, bottom right, top right, then the texture rectangle and the normal
        float[][] faces = {
                {l, by, bz, l, ay, bz, r, ay, bz, r, by, bz, u + td, v + td + skip, tw, th, 0, 0, 1},
                {r, by, az, r, ay, az, l, ay, az, l, by, az, u + 2 * td + tw, v + td + skip, tw, th, 0, 0, -1},
                {l, by, az, l, ay, az, l, ay, bz, l, by, bz, u, v + td + skip, td, th, -1, 0, 0},
                {r, by, bz, r, ay, bz, r, ay, az, r, by, az, u + td + tw, v + td + skip, td, th, 1, 0, 0},
                {l, by, az, l, by, bz, r, by, bz, r, by, az, u + td, v, tw, td, 0, 1, 0},
                {l, ay, bz, l, ay, az, r, ay, az, r, ay, bz, u + td + tw, v, tw, td, 0, -1, 0}};
        int color = (int) (Math.min(1, f.alpha) * 255) << 24 | rgb;
        ctx.submitNodeCollector().submitCustomGeometry(ctx.poseStack(), RenderTypes.entityTranslucent(texture), (m, vc) -> {
            for (float[] q : faces) {
                float u0 = q[12] / sheetW, v0 = q[13] / sheetH, u1 = (q[12] + q[14]) / sheetW, v1 = (q[13] + q[15]) / sheetH;
                Vec3 normal = f.x.scale(q[16] * (mirror ? -1 : 1)).add(f.y.scale(q[17])).add(f.z.scale(q[18]));
                for (int i = 0; i < 4; i++) {
                    Vec3 at = f.at.add(f.x.scale(q[i * 3] * PIXEL)).add(f.y.scale(q[i * 3 + 1] * PIXEL))
                            .add(f.z.scale(q[i * 3 + 2] * PIXEL));
                    vertex(vc, m, at, i < 2 ? u0 : u1, i == 1 || i == 2 ? v1 : v0, color, f.light, normal);
                }
            }
        });
    }

    private static void vertex(VertexConsumer vc, com.mojang.blaze3d.vertex.PoseStack.Pose m, Vec3 at, float u, float v,
                               int color, int light, Vec3 normal) {
        vc.addVertex(m, (float) at.x, (float) at.y, (float) at.z).setColor(color).setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(m, (float) normal.x, (float) normal.y, (float) normal.z);
    }
}
