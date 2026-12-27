package com.astravisuals.client.module.modules.visuals;

import com.google.gson.Gson;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * Tung Tung Tung Sahur pops up beside the player, takes three loud steps and hits them away with his bat.
 * The model and its movement are baked from the author's Blockbench file (assets/astravisuals/sahur).
 */
final class SahurStrike {

    /** The three steps, the hit and the last tick, as they are in the model's animation. */
    static final int STEP_1 = 12, STEP_2 = 18, STEP_3 = 24, HIT_AT = 35, END = 50;

    /** How far in front of the model's middle the bat comes down. */
    private static final double REACH = 2.95;
    private static final float PX = 1 / 16f;
    private static final Identifier SKIN = Identifier.fromNamespaceAndPath("astravisuals", "sahur/sahur.png");
    private static final int FULL_BRIGHT = 0xF000F0;

    /** Corners of the faces, in the order north, east, south, west, up, down: which end of x, y and z. */
    private static final int[][] FACES = {
            {1, 1, 0, 1, 0, 0, 0, 0, 0, 0, 1, 0}, {1, 1, 1, 1, 0, 1, 1, 0, 0, 1, 1, 0},
            {0, 1, 1, 0, 0, 1, 1, 0, 1, 1, 1, 1}, {0, 1, 0, 0, 0, 0, 0, 0, 1, 0, 1, 1},
            {0, 1, 0, 0, 1, 1, 1, 1, 1, 1, 1, 0}, {0, 0, 1, 0, 0, 0, 1, 0, 0, 1, 0, 1}};
    private static final int[][] OUT = {{0, 0, -1}, {1, 0, 0}, {0, 0, 1}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}};

    private static final class Bone {
        String name;
        int parent;
        float[] origin;
        /** Rows of tick, x, y, z. */
        float[][] position, rotation, scale;
    }

    private static final class Model {
        Bone[] bones;
        /** Bone, from, to, the point it turns around, its turn, then u0 v0 u1 v1 of six faces. */
        float[][] cubes;
    }

    private static Model model;

    private static Model model() {
        if (model == null) {
            Model read = null;
            try (InputStream in = SahurStrike.class.getResourceAsStream("/assets/astravisuals/sahur/sahur.json")) {
                read = new Gson().fromJson(new InputStreamReader(in, StandardCharsets.UTF_8), Model.class);
            } catch (Exception e) {
                com.astravisuals.AstraMod.LOGGER.warn("Could not read the Sahur model", e);
            }
            if (read == null) {
                read = new Model();
                read.bones = new Bone[0];
                read.cubes = new float[0][];
            }
            model = read;
        }
        return model;
    }

    private final Vec3 at, dir, foot;

    SahurStrike(ClientLevel level, Vec3 at, Vec3 watcher) {
        this.at = at;
        this.dir = side(level, at, watcher);
        this.foot = at.subtract(dir.scale(REACH));
    }

    /** The side he comes from: seen from the side, with room and a floor to walk on. */
    private static Vec3 side(ClientLevel level, Vec3 at, Vec3 watcher) {
        Vec3 look = at.subtract(watcher).multiply(1, 0, 1);
        look = look.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : look.normalize();
        double facing = Math.atan2(look.z, look.x);
        Vec3 best = null;
        double most = -1;
        for (int i = 0; i < 12; i++) {
            double a = facing + Math.PI / 2 + i * Math.PI / 6;
            Vec3 d = new Vec3(Math.cos(a), 0, Math.sin(a));
            double score = 1 - Math.abs(d.dot(look)) + Math.random() * 0.05;
            for (double back = 1; back <= 3.4; back += 0.6) {
                double x = at.x - d.x * back, z = at.z - d.z * back;
                if (!solid(level, x, at.y + 0.5, z) && !solid(level, x, at.y + 1.6, z)) score += 0.4;
                if (solid(level, x, at.y - 0.2, z)) score += 0.2;
            }
            if (score > most) {
                most = score;
                best = d;
            }
        }
        return best;
    }

    private static boolean solid(ClientLevel level, double x, double y, double z) {
        BlockPos pos = BlockPos.containing(x, y, z);
        return !level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    Vec3 direction() {
        return dir;
    }

    /** Where his feet are. */
    Vec3 standing(int age) {
        Model m = model();
        float[] p = m.bones.length == 0 ? null : at(m.bones[0].position, age);
        return p == null ? foot : foot.add(dir.scale(-p[2] * PX));
    }

    private static float[] at(float[][] keys, float tick) {
        if (keys == null) return null;
        int i = 0;
        while (i < keys.length - 1 && keys[i + 1][0] <= tick) i++;
        float[] a = keys[i], b = keys[Math.min(i + 1, keys.length - 1)];
        float f = b[0] <= a[0] ? 0 : Math.max(0, (tick - a[0]) / (b[0] - a[0]));
        return new float[]{a[1] + (b[1] - a[1]) * f, a[2] + (b[2] - a[2]) * f, a[3] + (b[3] - a[3]) * f};
    }

    private static Matrix4f[] pose(Model m, float tick) {
        Matrix4f[] all = new Matrix4f[m.bones.length];
        for (int i = 0; i < all.length; i++) {
            Bone b = m.bones[i];
            Matrix4f to = b.parent < 0 ? new Matrix4f().scale(PX) : new Matrix4f(all[b.parent]);
            float[] move = at(b.position, tick), turn = at(b.rotation, tick), size = at(b.scale, tick), o = b.origin;
            to.translate(o[0], o[1], o[2]);
            if (move != null) to.translate(move[0], move[1], move[2]);
            if (turn != null) to.rotateZYX((float) Math.toRadians(turn[2]), (float) Math.toRadians(turn[1]), (float) Math.toRadians(turn[0]));
            if (size != null) to.scale(size[0], size[1], size[2]);
            all[i] = to.translate(-o[0], -o[1], -o[2]);
        }
        return all;
    }

    void render(LevelRenderContext ctx, float age, int color) {
        Model m = model();
        if (age <= 0.2f || age >= END - 0.2f || m.bones.length == 0) return;
        Minecraft mc = Minecraft.getInstance();
        Vec3 camera = mc.gameRenderer.mainCamera().position();
        BlockPos pos = BlockPos.containing(at.x, at.y + 1, at.z);
        int light = mc.level == null ? FULL_BRIGHT
                : Math.max(7, mc.level.getBrightness(LightLayer.BLOCK, pos)) << 4 | mc.level.getBrightness(LightLayer.SKY, pos) << 20;
        Matrix4f[] bones = pose(m, age);
        var pose = ctx.poseStack();
        pose.pushPose();
        pose.translate(foot.x - camera.x, foot.y - camera.y, foot.z - camera.z);
        pose.mulPose(Axis.YP.rotationDegrees((float) Math.toDegrees(Math.atan2(-dir.x, -dir.z))));
        ctx.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.entityTranslucent(SKIN),
                (last, vc) -> draw(vc, last, m, bones, 0xFF000000 | color, light));
        pose.popPose();
    }

    private static void draw(VertexConsumer vc, PoseStack.Pose last, Model m, Matrix4f[] bones, int color, int light) {
        Matrix4f to = new Matrix4f();
        Vector3f p = new Vector3f();
        for (float[] c : m.cubes) {
            to.set(bones[(int) c[0]]);
            if (c[9] != 0) to.translate(c[7], c[8], 0).rotateZ((float) Math.toRadians(c[9])).translate(-c[7], -c[8], 0);
            for (int f = 0; f < 6; f++) {
                int[] q = FACES[f], out = OUT[f];
                to.transformDirection(out[0], out[1], out[2], p).normalize();
                float nx = p.x, ny = p.y, nz = p.z;
                int uv = 10 + f * 4;
                for (int k = 0; k < 4; k++) {
                    to.transformPosition(q[k * 3] == 0 ? c[1] : c[4], q[k * 3 + 1] == 0 ? c[2] : c[5], q[k * 3 + 2] == 0 ? c[3] : c[6], p);
                    vc.addVertex(last, p.x, p.y, p.z).setColor(color)
                            .setUv(c[k < 2 ? uv : uv + 2] / 512f, c[k == 0 || k == 3 ? uv + 1 : uv + 3] / 512f)
                            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(last, nx, ny, nz);
                }
            }
        }
    }
}
