package com.astravisuals.client.module.modules.visuals;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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

import java.util.ArrayList;
import java.util.List;

/**
 * A chess bishop built of pixels like a mob that comes flying from far away along a diagonal, knocks the player off their square
 * and stays standing on it for a moment, the way a piece is taken on a board.
 */
final class BishopStrike {

    /** The tick of the hit, the one when the piece stands again, and its last one. */
    static final int HIT_AT = 13, STAND_AT = HIT_AT + 4, LEAVE_AT = 74, END = 84;

    private static final double FROM = 46, ABOVE = 9;
    /** One pixel, the size it has on every block and mob. */
    private static final float PX = 1 / 16f;
    private static final float TALL = PX * 23, LEAN = 78;
    private static final int FULL_BRIGHT = 0xF000F0, IVORY = 0xF4E8CC;
    private static final Identifier WHITE = Identifier.fromNamespaceAndPath("astravisuals", "angel/white.png");

    /** The piece in boxes like any mob: half its width, from which pixel up, how many pixels. */
    private static final int[][] BOXES = {
            {5, 0, 2}, {4, 2, 2}, {3, 4, 1}, {2, 5, 7}, {4, 12, 1}, {3, 13, 6}, {2, 19, 2}, {1, 21, 2}};
    /** The faces of a box: the way out, then the two ways along it. */
    private static final int[][] FACES = {
            {1, 0, 0, 0, 0, -1, 0, 1, 0}, {-1, 0, 0, 0, 0, 1, 0, 1, 0}, {0, 0, 1, 1, 0, 0, 0, 1, 0},
            {0, 0, -1, -1, 0, 0, 0, 1, 0}, {0, 1, 0, 1, 0, 0, 0, 0, -1}, {0, -1, 0, 1, 0, 0, 0, 0, 1}};

    private record Tile(float x, float z, boolean dark, float far) {
    }

    private final Vec3 at, dir;
    private final float yaw;
    private final List<Tile> board = new ArrayList<>();

    BishopStrike(ClientLevel level, Vec3 at, Vec3 watcher) {
        this.at = at;
        this.dir = diagonal(level, at, watcher);
        this.yaw = (float) Math.toDegrees(Math.atan2(dir.x, dir.z));
        for (int x = -3; x <= 3; x++) {
            for (int z = -3; z <= 3; z++) {
                float far = (float) Math.sqrt(x * x + z * z);
                if (far > 2.9f) continue;
                // no squares hanging in the air or drawn through a wall
                double wx = at.x + x, wz = at.z + z;
                boolean open = level.getBlockState(BlockPos.containing(wx, at.y + 0.3, wz)).getCollisionShape(level,
                        BlockPos.containing(wx, at.y + 0.3, wz)).isEmpty();
                boolean ground = !level.getBlockState(BlockPos.containing(wx, at.y - 0.1, wz)).getCollisionShape(level,
                        BlockPos.containing(wx, at.y - 0.1, wz)).isEmpty();
                if (open && ground) board.add(new Tile(x, z, (x + z & 1) != 0, far));
            }
        }
    }

    /** The way it flies: a bishop only knows the four diagonals. The one seen best from the side, with free sky, wins. */
    private static Vec3 diagonal(ClientLevel level, Vec3 at, Vec3 watcher) {
        Vec3 look = at.subtract(watcher).multiply(1, 0, 1);
        look = look.lengthSqr() < 1e-4 ? new Vec3(0, 0, 1) : look.normalize();
        Vec3 best = null;
        double most = -1;
        double s = Math.sqrt(0.5);
        for (double[] way : new double[][]{{s, s}, {s, -s}, {-s, s}, {-s, -s}}) {
            Vec3 d = new Vec3(way[0], 0, way[1]);
            double score = 1 - Math.abs(d.dot(look)) + (d.dot(look) > 0.75 ? -0.2 : 0) + Math.random() * 0.05;
            int free = 0;
            for (int i = 1; i <= 12; i++) {
                double back = i * FROM / 14;
                BlockPos pos = BlockPos.containing(at.x - d.x * back, at.y + 1.2 + ABOVE * back / FROM, at.z - d.z * back);
                if (level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) free++;
            }
            score += free / 12.0 * 1.2;
            if (score > most) {
                most = score;
                best = d;
            }
        }
        return best;
    }

    Vec3 direction() {
        return dir;
    }

    private static float smooth(float from, float to, float age) {
        float f = Math.max(0, Math.min(1, (age - from) / (to - from)));
        return f * f * (3 - 2 * f);
    }

    /** How far it still has to go, 1 to 0; it gains speed all the way. */
    private static double left(float age) {
        double t = Math.max(0, Math.min(1, age / HIT_AT));
        return 1 - (0.35 * t + 0.65 * t * t);
    }

    /** The middle of the piece while it flies. */
    private Vec3 flying(float age) {
        double left = left(age);
        return at.add(dir.scale(-FROM * left - 0.95)).add(0, 1.05 + ABOVE * left, 0);
    }

    Vec3 middle(float age) {
        return age < HIT_AT ? flying(age) : at.add(0, TALL / 2, 0);
    }

    void render(LevelRenderContext ctx, float age, int tint, boolean picked) {
        if (age > END) return;
        Minecraft mc = Minecraft.getInstance();
        Vec3 camera = mc.gameRenderer.mainCamera().position();
        var pose = ctx.poseStack();
        int light = picked ? tint : 0xFFE9B8;

        board(ctx, pose, camera, age, light);

        float since = age - HIT_AT;
        float lean = since < 0 ? LEAN : LEAN * (float) (Math.exp(-0.42 * since) * Math.cos(0.8 * since));
        double tilt = Math.toRadians(LEAN);
        Vec3 axis = new Vec3(dir.x * Math.sin(tilt), Math.cos(tilt), dir.z * Math.sin(tilt));
        Vec3 foot;
        if (since < 0) {
            foot = flying(age).subtract(axis.scale(TALL / 2));
        } else {
            float go = smooth(0, STAND_AT - HIT_AT, since);
            foot = flying(HIT_AT).subtract(axis.scale(TALL / 2)).lerp(at, go).add(0, 0.35 * Math.sin(Math.PI * go), 0);
        }
        float size = (age < 2 ? smooth(-0.5f, 2, age) : 1) * (1 - smooth(LEAVE_AT, END, age));
        if (size < 0.01f) return;

        BlockPos pos = BlockPos.containing(at.x, at.y + 1, at.z);
        int bright = since < 0 ? FULL_BRIGHT
                : mc.level == null ? FULL_BRIGHT
                : Math.max(7, mc.level.getBrightness(LightLayer.BLOCK, pos)) << 4 | mc.level.getBrightness(LightLayer.SKY, pos) << 20;

        pose.pushPose();
        pose.translate(foot.x - camera.x, foot.y - camera.y, foot.z - camera.z);
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        pose.mulPose(Axis.XP.rotationDegrees(lean));
        // it spins in the air and ends with the cut in its head towards the way it came
        float turn = since < 0 ? (HIT_AT - age) * 46 : 0;
        pose.mulPose(Axis.YP.rotationDegrees(turn + 180 + 150 * smooth(LEAVE_AT - 2, END, age)));
        pose.scale(size, size, size);
        piece(ctx, pose, picked ? tint : IVORY, bright);
        pose.popPose();

        if (age < HIT_AT + 5) streaks(ctx, pose, camera, age, light);
        if (since >= 0 && since < 12) shock(ctx, pose, camera, since, light);
    }

    private static void piece(LevelRenderContext ctx, PoseStack pose, int rgb, int light) {
        ctx.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.entityTranslucent(WHITE), (m, vc) -> {
            for (int i = 0; i < BOXES.length; i++) {
                int[] box = BOXES[i];
                int half = box[0], low = box[1], tall = box[2];
                for (int f = 0; f < FACES.length; f++) {
                    int[] d = FACES[f];
                    boolean flat = d[1] != 0;
                    int rows = flat ? half * 2 : tall;
                    // what another box covers anyway is left out
                    int hidden = !flat ? 0 : d[1] > 0 ? i + 1 < BOXES.length ? BOXES[i + 1][0] : 0 : i > 0 ? BOXES[i - 1][0] : 0;
                    for (int a = 0; a < half * 2; a++) {
                        for (int b = 0; b < rows; b++) {
                            if (flat && Math.max(Math.abs(2 * a + 1 - 2 * half), Math.abs(2 * b + 1 - 2 * half)) < 2 * hidden) continue;
                            int color = 0xFF000000 | pixel(rgb, f, a, b, half, low, tall, flat);
                            for (int k = 0; k < 4; k++) {
                                float u = a + (k == 1 || k == 2 ? 1 : 0) - half, v = b + (k > 1 ? 1 : 0);
                                float x = d[0] * half + d[3] * u, z = d[2] * half + d[5] * u, y = low + v;
                                if (flat) {
                                    x = u;
                                    z = d[8] * (v - half);
                                    y = d[1] > 0 ? low + tall : low;
                                }
                                put(vc, m, x * PX, y * PX, z * PX, color, light, d[0], d[1], d[2]);
                            }
                        }
                    }
                }
            }
        });
    }

    /** The colour of one pixel: four shades of bone, dark under an edge, light on top of one, and the cut in the head. */
    private static int pixel(int rgb, int face, int a, int b, int half, int low, int tall, boolean flat) {
        int y = low + b;
        if (low == 13 && !flat) {
            // a staircase over the front of the head, running on around one side
            if (face == 2 && b == a / 2 + 2 && a > 0) return mix(rgb, 0x1C130C, 0.88f);
            if (face == 0 && b == 4 && a < 3) return mix(rgb, 0x1C130C, 0.88f);
        }
        int hash = (a * 73 + y * 151 + face * 37 + half * 19) * 0x9E3779B1;
        float shade = 0.97f - 0.055f * (hash >>> 30);
        if (!flat && tall > 1 && b == 0) shade -= 0.12f;
        if (!flat && tall > 1 && b == tall - 1) shade += low == 5 ? -0.16f : 0.03f;
        if (low == 12) shade -= 0.14f;
        if (!flat && (a == 0 || a == half * 2 - 1)) shade -= 0.04f;
        return mix(0x2B1D10, rgb, Math.min(1, shade));
    }

    /** Lines of speed behind it, like in a comic. */
    private void streaks(LevelRenderContext ctx, PoseStack pose, Vec3 camera, float age, int rgb) {
        float fade = age < HIT_AT ? smooth(0, 3, age) : 1 - smooth(HIT_AT, HIT_AT + 5, age);
        Vec3 head = flying(Math.min(age, HIT_AT)), tail = flying(Math.max(0, age - 4.5f));
        Vec3 along = head.subtract(tail);
        if (along.lengthSqr() < 0.01) return;
        Vec3 look = camera.subtract(head).normalize();
        Vec3 wide = along.normalize().cross(look);
        if (wide.lengthSqr() < 1e-4) return;
        Vec3 side = wide.normalize(), other = side.cross(along.normalize());
        pose.pushPose();
        pose.translate(head.x - camera.x, head.y - camera.y, head.z - camera.z);
        ctx.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.lightning(), (m, vc) -> {
            streak(vc, m, Vec3.ZERO, along, side.scale(0.4), 0.2f * fade, rgb);
            streak(vc, m, Vec3.ZERO, along.scale(0.7), side.scale(0.16), 0.36f * fade, 0xFFFFFF);
            for (int i = 0; i < 7; i++) {
                double a = i * 2.399, r = 0.2 + 0.4 * ((i * 3) % 7) / 7.0;
                Vec3 off = side.scale(Math.cos(a) * r).add(other.scale(Math.sin(a) * r));
                streak(vc, m, off, along.scale(0.45 + 0.6 * ((i * 5) % 7) / 7.0), side.scale(0.032), 0.75f * fade, i % 3 == 0 ? 0xFFFFFF : rgb);
            }
        });
        pose.popPose();
    }

    private static void streak(VertexConsumer vc, PoseStack.Pose m, Vec3 from, Vec3 along, Vec3 half, float alpha, int rgb) {
        int near = argb(alpha, rgb), far = argb(0, rgb);
        Vec3 to = from.subtract(along);
        Vec3[] c = {from.add(half), from.subtract(half), to.subtract(half.scale(0.2)), to.add(half.scale(0.2))};
        for (int k : new int[]{0, 1, 2, 3, 3, 2, 1, 0}) {
            vc.addVertex(m, (float) c[k].x, (float) c[k].y, (float) c[k].z).setColor(k < 2 ? near : far);
        }
    }

    /** A square made of pixels running away over the ground from the hit. */
    private void shock(LevelRenderContext ctx, PoseStack pose, Vec3 camera, float since, int rgb) {
        pose.pushPose();
        pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
        float go = since / 12f, cell = 0.125f;
        int out = 4 + Math.round(20 * (1 - (1 - go) * (1 - go)));
        ctx.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.lightning(), (m, vc) -> {
            for (int x = -out; x < out; x++) {
                for (int z = -out; z < out; z++) {
                    int deep = out - 1 - Math.max(x < 0 ? -x - 1 : x, z < 0 ? -z - 1 : z);
                    if (deep > 2) continue;
                    // it breaks up into single pixels as it goes
                    int hash = (x * 73 + z * 151) * 0x9E3779B1;
                    if ((hash >>> 24) / 255f < go * 1.1f - 0.1f + deep * 0.12f) continue;
                    int color = argb((0.75f - 0.2f * deep) * (1 - go * go), deep == 0 ? mix(rgb, 0xFFFFFF, 0.5f) : rgb);
                    float x0 = x * cell, z0 = z * cell, x1 = x0 + cell, z1 = z0 + cell;
                    vc.addVertex(m, x0, 0.06f, z0).setColor(color);
                    vc.addVertex(m, x0, 0.06f, z1).setColor(color);
                    vc.addVertex(m, x1, 0.06f, z1).setColor(color);
                    vc.addVertex(m, x1, 0.06f, z0).setColor(color);
                }
            }
        });
        pose.popPose();
    }

    /** A piece of a chess board glowing under the player, brightest on the square that is about to be taken. */
    private void board(LevelRenderContext ctx, PoseStack pose, Vec3 camera, float age, int rgb) {
        float gone = 1 - smooth(LEAVE_AT - 6, END - 2, age);
        if (gone <= 0 || board.isEmpty()) return;
        float hit = age < HIT_AT ? 0 : 1 - smooth(HIT_AT, HIT_AT + 10, age);
        pose.pushPose();
        pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
        ctx.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(WHITE), (m, vc) -> {
            for (Tile t : board) {
                float in = smooth(t.far * 1.6f, t.far * 1.6f + 4, age);
                boolean taken = t.far < 0.5f;
                float alpha = in * gone * (1 - t.far / 3.8f) * (taken ? 0.85f : 0.62f);
                int color = argb(alpha, taken ? mix(rgb, 0xFFFFFF, hit) : t.dark ? mix(0x15110E, rgb, 0.12f + 0.5f * hit) : mix(0xF6EEDD, rgb, 0.25f));
                float h = 0.5f * in, y = 0.03f;
                float[][] c = {{-h, -h}, {-h, h}, {h, h}, {h, -h}};
                for (float[] p : c) {
                    vc.addVertex(m, t.x + p[0], y, t.z + p[1]).setColor(color).setUv(0.5f, 0.5f)
                            .setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL_BRIGHT).setNormal(m, 0, 1, 0);
                }
            }
        });
        pose.popPose();
    }

    private static void put(VertexConsumer vc, PoseStack.Pose m, float x, float y, float z, int color, int light,
                            float nx, float ny, float nz) {
        vc.addVertex(m, x, y, z).setColor(color).setUv(0.5f, 0.5f).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light).setNormal(m, nx, ny, nz);
    }

    private static int argb(float alpha, int rgb) {
        return (int) (Math.max(0, Math.min(1, alpha)) * 255) << 24 | rgb & 0xFFFFFF;
    }

    private static int mix(int a, int b, float f) {
        f = Math.max(0, Math.min(1, f));
        int r = (int) ((a >> 16 & 255) + ((b >> 16 & 255) - (a >> 16 & 255)) * f);
        int g = (int) ((a >> 8 & 255) + ((b >> 8 & 255) - (a >> 8 & 255)) * f);
        int l = (int) ((a & 255) + ((b & 255) - (a & 255)) * f);
        return r << 16 | g << 8 | l;
    }
}
