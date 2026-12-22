package com.astravisuals.client.module.modules.visuals;

import com.astravisuals.client.gui.Theme;
import com.astravisuals.client.hud.EnemyTargets;
import com.astravisuals.client.module.Category;
import com.astravisuals.client.module.Module;
import com.astravisuals.client.module.setting.BooleanSetting;
import com.astravisuals.client.module.setting.ColorSetting;
import com.astravisuals.client.module.setting.ModeSetting;
import com.astravisuals.client.module.setting.NumberSetting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Something spinning around the players the Enemy HUD is showing. Only players in sight are marked. */
public class TargetEffects extends Module {

    private static final Identifier WHITE = texture("angel/white.png");
    private static final Identifier GLOW = texture("angel/glow.png");
    private static final Identifier COIN = texture("textures/target/coin.png");
    private static final int RINGS = 0, ORBITS = 1, LITECOIN = 2, SQUARES = 3, CRYSTALS = 4, SOULS = 5, MARKER = 6;
    private static final int MAX_TARGETS = 20;
    private static final float TAU = (float) (Math.PI * 2);

    private final ModeSetting mode = new ModeSetting("Mode",
            new String[]{"Rings", "Orbits", "Litecoin", "Squares", "Crystals", "Souls", "Marker"}, RINGS);
    private final ColorSetting tint = new ColorSetting("Color");
    private final NumberSetting size = new NumberSetting("Size", 1f, 0.6f, 1.8f, 0.1f, "x");
    private final NumberSetting speed = new NumberSetting("Speed", 1f, 0.2f, 3f, 0.1f, "x");
    private final BooleanSetting redOnHit = new BooleanSetting("Red on hit", true);

    public TargetEffects() {
        super("TargetEffects", "Rings, coins and shapes around the player shown by Enemy HUD", Category.VISUALS);
        add(mode);
        add(tint);
        add(size);
        add(speed);
        add(redOnHit);
        LevelRenderEvents.COLLECT_SUBMITS.register(this::render);
    }

    private static Identifier texture(String path) {
        return Identifier.fromNamespaceAndPath("astravisuals", path);
    }

    /** One frame around one player, in coordinates relative to the player's feet. */
    private record Frame(float time, float radius, float height, int color, Vector3f right, Vector3f up, Vector3f toCamera) {}

    private interface Shape {
        void draw(PoseStack.Pose m, VertexConsumer vc, Frame f);
    }

    private void render(LevelRenderContext ctx) {
        if (!isEnabled()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        var targets = EnemyTargets.get();
        if (targets.isEmpty()) return;

        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        var view = mc.gameRenderer.mainCamera();
        Vec3 camera = view.position();
        Vector3f right = new Vector3f(view.leftVector()).negate();
        Vector3f up = new Vector3f(view.upVector());
        float time = (float) (System.nanoTime() % 3_600_000_000_000L / 1e9) * speed.get();

        for (int i = 0; i < Math.min(MAX_TARGETS, targets.size()); i++) {
            Player target = targets.get(i);
            Vec3 at = target.getPosition(partial);
            Vector3f toCamera = new Vector3f((float) (camera.x - at.x), (float) (camera.y - at.y), (float) (camera.z - at.z));
            int color = tint.rgb(Theme.highlight(), i * 0.13f);
            if (redOnHit.get() && target.hurtTime > 0) color = mix(color, 0xFF3344, Math.min(1, target.hurtTime / 6f));
            Frame frame = new Frame(time, (target.getBbWidth() * 0.5f + 0.42f) * size.get(), target.getBbHeight(),
                    color, right, up, toCamera);

            var pose = ctx.poseStack();
            pose.pushPose();
            pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
            switch (mode.getIndex()) {
                case RINGS -> submit(ctx, pose, WHITE, frame, this::rings);
                case ORBITS -> submit(ctx, pose, WHITE, frame, this::orbits);
                case LITECOIN -> {
                    submit(ctx, pose, COIN, frame, this::coins);
                    submit(ctx, pose, GLOW, frame, this::coinGlow);
                }
                case SQUARES -> {
                    submit(ctx, pose, WHITE, frame, this::squares);
                    submit(ctx, pose, GLOW, frame, this::squareGlow);
                }
                case CRYSTALS -> {
                    submit(ctx, pose, WHITE, frame, this::crystals);
                    submit(ctx, pose, GLOW, frame, this::crystalGlow);
                }
                case SOULS -> submit(ctx, pose, GLOW, frame, this::souls);
                case MARKER -> submit(ctx, pose, WHITE, frame, this::marker);
                default -> { }
            }
            pose.popPose();
        }
    }

    private static void submit(LevelRenderContext ctx, PoseStack pose, Identifier texture, Frame frame, Shape shape) {
        ctx.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(texture),
                (m, vc) -> shape.draw(m, vc, frame));
    }

    // ---- rings ----

    /** A ring sweeping from feet to head, dragging a soft curtain behind it. */
    private void rings(PoseStack.Pose m, VertexConsumer vc, Frame f) {
        float phase = f.time * 2.2f;
        float y = f.height * (0.5f + 0.5f * (float) Math.sin(phase));
        float tail = y - f.height * 0.32f * (float) Math.cos(phase);
        tail = Math.max(0, Math.min(f.height, tail));
        int steps = 48;
        for (int i = 0; i < steps; i++) {
            float a = TAU * i / steps, b = TAU * (i + 1) / steps;
            Vector3f top0 = circle(f.radius, a, y), top1 = circle(f.radius, b, y);
            fade(vc, m, top0, top1, circle(f.radius, b, tail), circle(f.radius, a, tail), argb(0.5f, f.color), argb(0, f.color));
            tube(vc, m, f, top0, top1, 0.022f, argb(1, light(f.color, 0.35f)));
        }
    }

    /** Three tilted hoops turning around the chest, each with a bright bead. */
    private void orbits(PoseStack.Pose m, VertexConsumer vc, Frame f) {
        int steps = 48;
        for (int ring = 0; ring < 3; ring++) {
            float yaw = f.time * (0.9f + ring * 0.25f) + ring * TAU / 3;
            float tilt = 0.45f + 0.12f * ring;
            float radius = f.radius * (1f + 0.09f * ring);
            Vector3f previous = null;
            float head = f.time * (2.4f + ring * 0.4f) * (ring == 1 ? -1 : 1);
            for (int i = 0; i <= steps; i++) {
                float a = TAU * i / steps;
                Vector3f p = circle(radius, a, 0).rotateX(tilt).rotateY(yaw).add(0, f.height * 0.55f, 0);
                if (previous != null) {
                    float behind = ((head - a) * (ring == 1 ? -1 : 1) % TAU + TAU) % TAU;
                    float glow = 1 - behind / TAU;
                    tube(vc, m, f, previous, p, 0.008f + 0.022f * glow * glow, argb(0.25f + 0.75f * glow, light(f.color, glow * 0.4f)));
                }
                previous = p;
            }
        }
    }

    // ---- coins ----

    private Vector3f coinAt(Frame f, int i) {
        float a = f.time * 1.3f + TAU * i / 5;
        float y = f.height * 0.55f + f.height * 0.2f * (float) Math.sin(f.time * 1.7f + i * 2.5f);
        return circle(f.radius * 1.1f, a, y);
    }

    private void coins(PoseStack.Pose m, VertexConsumer vc, Frame f) {
        float r = 0.17f * size.get(), depth = 0.025f * size.get();
        int steps = 20;
        for (int i = 0; i < 5; i++) {
            Vector3f c = coinAt(f, i);
            float spin = f.time * 2.6f + i * 1.3f;
            Vector3f side = new Vector3f((float) Math.cos(spin), 0, (float) Math.sin(spin));
            Vector3f normal = new Vector3f(-side.z, 0, side.x);
            for (int face = -1; face <= 1; face += 2) {
                Vector3f middle = new Vector3f(normal).mul(depth * face).add(c);
                for (int s = 0; s < steps; s++) {
                    float a = TAU * s / steps, b = TAU * (s + 1) / steps;
                    // u is mirrored on the back so the letter reads the right way from both sides
                    float ax = (float) Math.cos(a), ay = (float) Math.sin(a), bx = (float) Math.cos(b), by = (float) Math.sin(b);
                    Vector3f pa = new Vector3f(side).mul(ax * r * face).add(middle).add(0, ay * r, 0);
                    Vector3f pb = new Vector3f(side).mul(bx * r * face).add(middle).add(0, by * r, 0);
                    int tint = 0xFFFFFFFF;
                    vertex(vc, m, middle, 0.5f, 0.5f, tint);
                    vertex(vc, m, pa, 0.5f + ax * 0.5f, 0.5f - ay * 0.5f, tint);
                    vertex(vc, m, pb, 0.5f + bx * 0.5f, 0.5f - by * 0.5f, tint);
                    vertex(vc, m, middle, 0.5f, 0.5f, tint);
                }
            }
            for (int s = 0; s < steps; s++) {
                float a = TAU * s / steps, b = TAU * (s + 1) / steps;
                Vector3f pa = new Vector3f(side).mul((float) Math.cos(a) * r).add(c).add(0, (float) Math.sin(a) * r, 0);
                Vector3f pb = new Vector3f(side).mul((float) Math.cos(b) * r).add(c).add(0, (float) Math.sin(b) * r, 0);
                Vector3f offset = new Vector3f(normal).mul(depth);
                // the rim samples the silver edge of the coin picture
                int tint = argb(1, shade(0xFFFFFF, 0.7f + 0.2f * (float) Math.sin(a)));
                vertex(vc, m, new Vector3f(pa).add(offset), 0.5f, 0.04f, tint);
                vertex(vc, m, new Vector3f(pb).add(offset), 0.5f, 0.04f, tint);
                vertex(vc, m, new Vector3f(pb).sub(offset), 0.5f, 0.04f, tint);
                vertex(vc, m, new Vector3f(pa).sub(offset), 0.5f, 0.04f, tint);
            }
        }
    }

    private void coinGlow(PoseStack.Pose m, VertexConsumer vc, Frame f) {
        for (int i = 0; i < 5; i++) billboard(vc, m, f, behind(f, coinAt(f, i)), 0.34f * size.get(), argb(0.45f, f.color));
    }

    // ---- squares ----

    private Vector3f squareAt(Frame f, int i) {
        float a = f.time * (i % 2 == 0 ? 1.1f : -0.8f) + TAU * i / 9;
        float y = f.height * (0.1f + 0.9f * ((i * 0.618f) % 1)) + 0.07f * (float) Math.sin(f.time * 2 + i);
        return circle(f.radius * (1f + 0.18f * (i % 3 - 1)), a, y);
    }

    private void squares(PoseStack.Pose m, VertexConsumer vc, Frame f) {
        for (int i = 0; i < 9; i++) {
            Vector3f c = squareAt(f, i);
            float r = (0.055f + 0.02f * (i % 3)) * size.get();
            float spin = f.time * 1.9f + i;
            Vector3f[] p = new Vector3f[8];
            for (int k = 0; k < 8; k++) {
                p[k] = new Vector3f((k & 1) == 0 ? -r : r, (k & 2) == 0 ? -r : r, (k & 4) == 0 ? -r : r)
                        .rotateX(spin * 0.7f).rotateY(spin).add(c);
            }
            int[][] faces = {{0, 1, 3, 2}, {4, 6, 7, 5}, {0, 4, 5, 1}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 5, 7, 3}};
            float[] light = {0.8f, 0.9f, 0.6f, 1f, 0.7f, 0.85f};
            for (int k = 0; k < 6; k++) {
                int[] q = faces[k];
                quad(vc, m, p[q[0]], p[q[1]], p[q[2]], p[q[3]], argb(0.9f, shade(light(f.color, 0.2f), light[k])));
            }
            // white edges keep each cube crisp against any background
            int[][] edges = {{0, 1}, {2, 3}, {4, 5}, {6, 7}, {0, 2}, {1, 3}, {4, 6}, {5, 7}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
            for (int[] e : edges) tube(vc, m, f, p[e[0]], p[e[1]], 0.006f * size.get(), argb(1, light(f.color, 0.75f)));
        }
    }

    private void squareGlow(PoseStack.Pose m, VertexConsumer vc, Frame f) {
        for (int i = 0; i < 9; i++) billboard(vc, m, f, behind(f, squareAt(f, i)), 0.19f * size.get(), argb(0.4f, f.color));
    }

    // ---- crystals ----

    private Vector3f crystalAt(Frame f, int i) {
        float a = f.time * 0.7f + TAU * i / 7;
        float y = f.height * (i % 2 == 0 ? 0.75f : 0.32f) + 0.09f * (float) Math.sin(f.time * 2.4f + i * 1.7f);
        return circle(f.radius * 1.08f, a, y);
    }

    /** Long diamonds, each with its point turned towards the middle of the player. */
    private void crystals(PoseStack.Pose m, VertexConsumer vc, Frame f) {
        float length = 0.2f * size.get(), width = 0.065f * size.get();
        for (int i = 0; i < 7; i++) {
            Vector3f c = crystalAt(f, i);
            Vector3f axis = new Vector3f(0, f.height * 0.55f, 0).sub(c).normalize();
            Vector3f u = new Vector3f(axis).cross(0, 1, 0).normalize();
            Vector3f v = new Vector3f(axis).cross(u);
            float spin = f.time * 1.5f + i;
            Vector3f tip = new Vector3f(axis).mul(length).add(c), tail = new Vector3f(axis).mul(-length).add(c);
            for (int k = 0; k < 4; k++) {
                float a = spin + TAU * k / 4, b = spin + TAU * (k + 1) / 4;
                Vector3f pa = new Vector3f(u).mul((float) Math.cos(a) * width).add(new Vector3f(v).mul((float) Math.sin(a) * width)).add(c);
                Vector3f pb = new Vector3f(u).mul((float) Math.cos(b) * width).add(new Vector3f(v).mul((float) Math.sin(b) * width)).add(c);
                float lit = 0.55f + 0.45f * Math.abs((float) Math.cos(a));
                quad(vc, m, tip, pa, pb, tip, argb(0.85f, shade(light(f.color, 0.45f), lit)));
                quad(vc, m, tail, pb, pa, tail, argb(0.85f, shade(f.color, lit)));
                tube(vc, m, f, tip, pa, 0.004f, argb(0.9f, light(f.color, 0.8f)));
                tube(vc, m, f, tail, pa, 0.004f, argb(0.9f, light(f.color, 0.8f)));
            }
        }
    }

    private void crystalGlow(PoseStack.Pose m, VertexConsumer vc, Frame f) {
        for (int i = 0; i < 7; i++) billboard(vc, m, f, behind(f, crystalAt(f, i)), 0.24f * size.get(), argb(0.45f, f.color));
    }

    // ---- souls ----

    /** Three comets climbing and diving around the body, each a chain of fading glows. */
    private void souls(PoseStack.Pose m, VertexConsumer vc, Frame f) {
        int length = 26;
        for (int soul = 0; soul < 3; soul++) {
            // tail first, so the bright head is painted on top
            for (int k = length - 1; k >= 0; k--) {
                float t = f.time - k * 0.028f;
                float a = t * 3.2f + TAU * soul / 3;
                float y = f.height * (0.52f + 0.38f * (float) Math.sin(t * 1.9f + soul * 2.1f));
                float left = 1 - k / (float) length;
                Vector3f p = circle(f.radius, a, y);
                billboard(vc, m, f, p, (0.04f + 0.14f * left) * size.get(), argb(left, f.color));
                if (k < 3) billboard(vc, m, f, p, 0.09f * size.get(), argb(0.9f, light(f.color, 0.85f)));
            }
        }
    }

    // ---- marker ----

    /** Four corner brackets facing the camera, turning and breathing over the chest. */
    private void marker(PoseStack.Pose m, VertexConsumer vc, Frame f) {
        float half = f.radius * 0.72f * (1f + 0.1f * (float) Math.sin(f.time * 3.5f));
        float roll = f.time * 1.4f + 0.9f * (float) Math.sin(f.time * 0.9f);
        // pulled towards the camera so the body does not cover it
        Vector3f middle = new Vector3f(0, f.height * 0.6f, 0);
        Vector3f near = new Vector3f(f.toCamera).sub(middle);
        float distance = near.length();
        float pull = Math.min(0.55f, distance * 0.5f);
        if (distance > 0.01f) middle.add(near.mul(pull / distance));
        float scale = distance > 0.01f ? 1 - pull / distance : 1;
        half *= scale;
        float thick = 0.045f * size.get() * scale, arm = half * 0.55f;
        for (int corner = 0; corner < 4; corner++) {
            float a = roll + TAU * corner / 4;
            Vector3f x = new Vector3f(f.right).mul((float) Math.cos(a)).add(new Vector3f(f.up).mul((float) Math.sin(a)));
            Vector3f y = new Vector3f(f.right).mul(-(float) Math.sin(a)).add(new Vector3f(f.up).mul((float) Math.cos(a)));
            // an L in the corner: one strip along x, one along y
            int color = argb(0.95f, light(f.color, 0.25f));
            quad(vc, m, point(middle, x, y, half, half), point(middle, x, y, half - arm, half),
                    point(middle, x, y, half - arm, half - thick), point(middle, x, y, half, half - thick), color);
            quad(vc, m, point(middle, x, y, half, half - thick), point(middle, x, y, half - thick, half - thick),
                    point(middle, x, y, half - thick, half - arm), point(middle, x, y, half, half - arm), color);
        }
    }

    // ---- geometry ----

    private static Vector3f point(Vector3f middle, Vector3f x, Vector3f y, float px, float py) {
        return new Vector3f(x).mul(px).add(new Vector3f(y).mul(py)).add(middle);
    }

    private static Vector3f circle(float radius, float angle, float y) {
        return new Vector3f((float) Math.cos(angle) * radius, y, (float) Math.sin(angle) * radius);
    }

    /** A step away from the camera, so a glow sits behind its shape instead of washing it out. */
    private static Vector3f behind(Frame f, Vector3f p) {
        Vector3f away = new Vector3f(p).sub(f.toCamera);
        return away.lengthSquared() < 1e-4f ? p : away.normalize().mul(0.12f).add(p);
    }

    /** A thin strip from a to b that always turns its flat side to the camera. */
    private static void tube(VertexConsumer vc, PoseStack.Pose m, Frame f, Vector3f a, Vector3f b, float half, int color) {
        Vector3f side = new Vector3f(b).sub(a).cross(new Vector3f(f.toCamera).sub(a));
        if (side.lengthSquared() < 1e-10f) return;
        side.normalize().mul(half);
        quad(vc, m, new Vector3f(a).add(side), new Vector3f(b).add(side), new Vector3f(b).sub(side), new Vector3f(a).sub(side), color);
    }

    private static void billboard(VertexConsumer vc, PoseStack.Pose m, Frame f, Vector3f c, float half, int color) {
        Vector3f x = new Vector3f(f.right).mul(half), y = new Vector3f(f.up).mul(half);
        vertex(vc, m, new Vector3f(c).sub(x).sub(y), 0, 1, color);
        vertex(vc, m, new Vector3f(c).add(x).sub(y), 1, 1, color);
        vertex(vc, m, new Vector3f(c).add(x).add(y), 1, 0, color);
        vertex(vc, m, new Vector3f(c).sub(x).add(y), 0, 0, color);
    }

    /** A plain coloured quad. */
    private static void quad(VertexConsumer vc, PoseStack.Pose m, Vector3f a, Vector3f b, Vector3f c, Vector3f d, int color) {
        vertex(vc, m, a, 0.5f, 0.5f, color);
        vertex(vc, m, b, 0.5f, 0.5f, color);
        vertex(vc, m, c, 0.5f, 0.5f, color);
        vertex(vc, m, d, 0.5f, 0.5f, color);
    }

    /** a and b take one colour, c and d the other; drawn from both sides. */
    private static void fade(VertexConsumer vc, PoseStack.Pose m, Vector3f a, Vector3f b, Vector3f c, Vector3f d, int near, int far) {
        vertex(vc, m, a, 0.5f, 0.5f, near);
        vertex(vc, m, b, 0.5f, 0.5f, near);
        vertex(vc, m, c, 0.5f, 0.5f, far);
        vertex(vc, m, d, 0.5f, 0.5f, far);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose m, Vector3f p, float u, float v, int color) {
        vc.addVertex(m, p.x, p.y, p.z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(0xF000F0).setNormal(m, 0, 1, 0);
    }

    private static int argb(float alpha, int rgb) {
        return (int) (Math.max(0, Math.min(1, alpha)) * 255) << 24 | rgb;
    }

    private static int mix(int from, int to, float by) {
        int r = (int) ((from >> 16 & 255) + ((to >> 16 & 255) - (from >> 16 & 255)) * by);
        int g = (int) ((from >> 8 & 255) + ((to >> 8 & 255) - (from >> 8 & 255)) * by);
        int b = (int) ((from & 255) + ((to & 255) - (from & 255)) * by);
        return r << 16 | g << 8 | b;
    }

    private static int light(int rgb, float by) {
        return mix(rgb, 0xFFFFFF, by);
    }

    private static int shade(int rgb, float by) {
        return mix(rgb, 0, 1 - by);
    }
}
