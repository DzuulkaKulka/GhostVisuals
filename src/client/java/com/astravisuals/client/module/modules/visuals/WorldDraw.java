package com.astravisuals.client.module.modules.visuals;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.function.BiConsumer;

/** Small helpers for glowing shapes in the world. All points are relative to the camera. */
final class WorldDraw {

    static final float TAU = (float) (Math.PI * 2);
    static final Identifier WHITE = Identifier.fromNamespaceAndPath("astravisuals", "angel/white.png");
    static final Identifier GLOW = Identifier.fromNamespaceAndPath("astravisuals", "angel/glow.png");

    private WorldDraw() {}

    static void submit(LevelRenderContext ctx, Identifier texture, BiConsumer<PoseStack.Pose, VertexConsumer> shape) {
        ctx.submitNodeCollector().submitCustomGeometry(ctx.poseStack(), RenderTypes.entityTranslucentEmissive(texture),
                shape::accept);
    }

    static Vector3f relative(Vec3 world) {
        Vec3 camera = Minecraft.getInstance().gameRenderer.mainCamera().position();
        return new Vector3f((float) (world.x - camera.x), (float) (world.y - camera.y), (float) (world.z - camera.z));
    }

    static void vertex(VertexConsumer vc, PoseStack.Pose m, Vector3f p, float u, float v, int color) {
        vc.addVertex(m, p.x, p.y, p.z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(0xF000F0).setNormal(m, 0, 1, 0);
    }

    /** a and b take the first colour, c and d the second. */
    static void quad(VertexConsumer vc, PoseStack.Pose m, Vector3f a, Vector3f b, Vector3f c, Vector3f d, int ab, int cd) {
        vertex(vc, m, a, 0.5f, 0.5f, ab);
        vertex(vc, m, b, 0.5f, 0.5f, ab);
        vertex(vc, m, c, 0.5f, 0.5f, cd);
        vertex(vc, m, d, 0.5f, 0.5f, cd);
    }

    /** A thin strip from a to b that turns its flat side to the camera. */
    static void line(VertexConsumer vc, PoseStack.Pose m, Vector3f a, Vector3f b, float half, int color) {
        Vector3f side = new Vector3f(b).sub(a).cross(new Vector3f(a).negate());
        if (side.lengthSquared() < 1e-12f) return;
        side.normalize().mul(half);
        quad(vc, m, new Vector3f(a).add(side), new Vector3f(b).add(side), new Vector3f(b).sub(side),
                new Vector3f(a).sub(side), color, color);
    }

    /** A textured square facing the camera. */
    static void sprite(VertexConsumer vc, PoseStack.Pose m, Vector3f c, float half, int color) {
        var camera = Minecraft.getInstance().gameRenderer.mainCamera();
        Vector3f x = new Vector3f(camera.leftVector()).mul(-half), y = new Vector3f(camera.upVector()).mul(half);
        vertex(vc, m, new Vector3f(c).sub(x).sub(y), 0, 1, color);
        vertex(vc, m, new Vector3f(c).add(x).sub(y), 1, 1, color);
        vertex(vc, m, new Vector3f(c).add(x).add(y), 1, 0, color);
        vertex(vc, m, new Vector3f(c).sub(x).add(y), 0, 0, color);
    }

    static Vector3f circle(Vector3f middle, float radius, float angle, float y) {
        return new Vector3f(middle.x + (float) Math.cos(angle) * radius, middle.y + y,
                middle.z + (float) Math.sin(angle) * radius);
    }

    static int argb(float alpha, int rgb) {
        return (int) (Math.max(0, Math.min(1, alpha)) * 255) << 24 | rgb & 0xFFFFFF;
    }

    static int mix(int from, int to, float by) {
        int r = (int) ((from >> 16 & 255) + ((to >> 16 & 255) - (from >> 16 & 255)) * by);
        int g = (int) ((from >> 8 & 255) + ((to >> 8 & 255) - (from >> 8 & 255)) * by);
        int b = (int) ((from & 255) + ((to & 255) - (from & 255)) * by);
        return r << 16 | g << 8 | b;
    }

    static int rainbow(float hue) {
        return java.awt.Color.HSBtoRGB(hue - (float) Math.floor(hue), 0.75f, 1f) & 0xFFFFFF;
    }

    /** Colour choices shared by the world effects. */
    static final String[] COLORS = {"Theme", "Rainbow", "White", "Red", "Green", "Blue", "Pink", "Gold"};

    static int color(int choice, float shift) {
        return switch (choice) {
            case 1 -> rainbow((System.currentTimeMillis() % 4000L) / 4000f + shift);
            case 2 -> 0xFFFFFF;
            case 3 -> 0xFF4455;
            case 4 -> 0x55FF88;
            case 5 -> 0x55AAFF;
            case 6 -> 0xFF77CC;
            case 7 -> 0xFFC933;
            default -> com.astravisuals.client.gui.Theme.highlight() & 0xFFFFFF;
        };
    }
}
