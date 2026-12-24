package com.astravisuals.client.module.modules.visuals;

import com.astravisuals.client.gui.Theme;
import com.astravisuals.client.mixin.SkyTextType;
import com.astravisuals.client.module.setting.ColorSetting;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.BlendFactor;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import org.joml.Vector3f;

import java.util.Optional;
import java.util.function.Consumer;

/**
 * A brush for glowing shapes in the world. Shapes are drawn by one shader (core/world_fx) that adds light on top of
 * the picture, so overlapping parts glow instead of cutting each other. Points are relative to the camera, plus
 * {@link #at}. Everything a module draws in one frame goes out in one batch.
 */
final class WorldFx {
    static final float TAU = (float) (Math.PI * 2);
    /** Shapes known to the shader. */
    static final int BALL = 0, RIBBON = 1, STAR = 2, CURTAIN = 3, FACE = 4, FACET = 5, GROUND = 7, AIM = 9,
            CIRCLE = 10, RUNE = 14, CONE = 20;

    private static final ColorTargetState LIGHT = new ColorTargetState(new BlendFunction(BlendFactor.ONE, BlendFactor.ONE_MINUS_SRC_ALPHA));
    private static final RenderType TYPE = type("world_fx", pipeline("world_fx").withColorTargetState(LIGHT)
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false)));
    /**
     * Clouds and rain are drawn later and would cover shapes seen against the sky. This leaves the depth of the
     * clearly visible parts behind, without touching the picture.
     */
    private static final RenderType DEPTH = type("world_fx_depth", pipeline("world_fx_depth").withShaderDefine("DEPTH_ONLY")
            .withColorTargetState(new ColorTargetState(Optional.empty(), LIGHT.format(), ColorTargetState.WRITE_NONE))
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true)));

    private static RenderPipeline.Builder pipeline(String name) {
        return RenderPipeline.builder()
                .withLocation(Identifier.fromNamespaceAndPath("astravisuals", "pipeline/" + name))
                .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.FOG)
                .withVertexShader(Identifier.fromNamespaceAndPath("astravisuals", "core/world_fx"))
                .withFragmentShader(Identifier.fromNamespaceAndPath("astravisuals", "core/world_fx"))
                .withVertexBinding(0, DefaultVertexFormat.ENTITY)
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withCull(false);
    }

    private static RenderType type(String name, RenderPipeline.Builder pipeline) {
        return SkyTextType.ghost$create("ghost_" + name, RenderSetup.builder(pipeline.build()).createRenderSetup());
    }

    private final PoseStack.Pose pose;
    private final VertexConsumer vc;
    /** Where the shape stands, relative to the camera. */
    final Vector3f at = new Vector3f();
    /** Directions of the screen, for shapes facing the camera. */
    final Vector3f right, up;
    /** Everything drawn is faded by this. */
    float fade = 1f;

    private int kind, a, b, c;
    private float nx, ny, nz;

    private WorldFx(PoseStack.Pose pose, VertexConsumer vc) {
        this.pose = pose;
        this.vc = vc;
        var camera = Minecraft.getInstance().gameRenderer.mainCamera();
        right = new Vector3f(camera.leftVector()).negate();
        up = new Vector3f(camera.upVector());
    }

    static void submit(LevelRenderContext ctx, Consumer<WorldFx> shape) {
        ctx.submitNodeCollector().submitCustomGeometry(ctx.poseStack(), TYPE, (m, vc) -> shape.accept(new WorldFx(m, vc)));
    }

    /** For shapes that can stand against the sky. */
    static void submitAbove(LevelRenderContext ctx, Consumer<WorldFx> shape) {
        submit(ctx, shape);
        ctx.submitNodeCollector().order(1).submitCustomGeometry(ctx.poseStack(), DEPTH, (m, vc) -> shape.accept(new WorldFx(m, vc)));
    }

    /** Picks the shape; the three numbers (0..3) mean what the shader says for that shape. */
    WorldFx shape(int kind, float a, float b, float c) {
        this.kind = kind;
        this.a = pack(a);
        this.b = pack(b);
        this.c = pack(c);
        return this;
    }

    private static int pack(float v) {
        return Math.round(Math.max(-3.2f, Math.min(3.2f, v)) * 10000);
    }

    /** The colour that shapes with a gradient run towards. */
    WorldFx second(int rgb) {
        nx = (rgb >> 16 & 255) / 127.5f - 1;
        ny = (rgb >> 8 & 255) / 127.5f - 1;
        nz = (rgb & 255) / 127.5f - 1;
        return this;
    }

    void vertex(float x, float y, float z, float u, float v, float alpha, int rgb) {
        int opaque = (int) (Math.max(0, Math.min(1, alpha * fade)) * 255);
        vc.addVertex(pose, at.x + x, at.y + y, at.z + z).setColor(opaque << 24 | rgb & 0xFFFFFF).setUv(u, v)
                .setUv1(kind, a).setUv2(b, c).setNormal(nx, ny, nz);
    }

    void vertex(Vector3f p, float u, float v, float alpha, int rgb) {
        vertex(p.x, p.y, p.z, u, v, alpha, rgb);
    }

    /** A square facing the camera. */
    void sprite(float x, float y, float z, float half, float alpha, int rgb) {
        float ax = right.x * half, ay = right.y * half, az = right.z * half;
        float bx = up.x * half, by = up.y * half, bz = up.z * half;
        vertex(x - ax - bx, y - ay - by, z - az - bz, -1, -1, alpha, rgb);
        vertex(x + ax - bx, y + ay - by, z + az - bz, 1, -1, alpha, rgb);
        vertex(x + ax + bx, y + ay + by, z + az + bz, 1, 1, alpha, rgb);
        vertex(x - ax + bx, y - ay + by, z - az + bz, -1, 1, alpha, rgb);
    }

    void ball(Vector3f p, float half, float core, float alpha, int rgb) {
        shape(BALL, core, 0, 0).sprite(p.x, p.y, p.z, half, alpha, rgb);
    }

    void star(Vector3f p, float half, float alpha, int rgb) {
        shape(STAR, 0, 0, 0).sprite(p.x, p.y, p.z, half, alpha, rgb);
    }

    /** A square lying on the ground. */
    void flat(float y, float half, float alpha, int rgb) {
        vertex(-half, y, -half, -1, -1, alpha, rgb);
        vertex(-half, y, half, -1, 1, alpha, rgb);
        vertex(half, y, half, 1, 1, alpha, rgb);
        vertex(half, y, -half, 1, -1, alpha, rgb);
    }

    /**
     * One smooth band through all the points, turned to the camera. {@code half} includes the glow; the bright core
     * takes {@code core} of it. Closed bands repeat the first point at the end.
     */
    void ribbon(Vector3f[] points, float[] half, float[] alpha, int[] rgb, float core, float hot) {
        int n = points.length;
        if (n < 2) return;
        shape(RIBBON, core, hot, 0);
        boolean closed = n > 3 && points[0].distanceSquared(points[n - 1]) < 1e-8f;
        float lx = 0, ly = 0, lz = 0;
        for (int i = 0; i < n; i++) {
            Vector3f p = points[i];
            Vector3f before = i > 0 ? points[i - 1] : closed ? points[n - 2] : p;
            Vector3f after = i < n - 1 ? points[i + 1] : closed ? points[1] : p;
            float tx = after.x - before.x, ty = after.y - before.y, tz = after.z - before.z;
            float ex = at.x + p.x, ey = at.y + p.y, ez = at.z + p.z;
            float sx = ty * ez - tz * ey, sy = tz * ex - tx * ez, sz = tx * ey - ty * ex;
            float length = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
            float scale = length < 1e-9f ? 0 : half[i] / length;
            sx *= scale;
            sy *= scale;
            sz *= scale;
            if (i > 0) {
                Vector3f q = points[i - 1];
                float u0 = (i - 1f) / (n - 1), u1 = i / (n - 1f);
                vertex(q.x + lx, q.y + ly, q.z + lz, u0, 1, alpha[i - 1], rgb[i - 1]);
                vertex(p.x + sx, p.y + sy, p.z + sz, u1, 1, alpha[i], rgb[i]);
                vertex(p.x - sx, p.y - sy, p.z - sz, u1, -1, alpha[i], rgb[i]);
                vertex(q.x - lx, q.y - ly, q.z - lz, u0, -1, alpha[i - 1], rgb[i - 1]);
            }
            lx = sx;
            ly = sy;
            lz = sz;
        }
    }

    // ---- colours ----

    static int mix(int from, int to, float by) {
        return WorldDraw.mix(from, to, Math.max(0, Math.min(1, by)));
    }

    static int color(ColorSetting setting, float shift) {
        return setting.rgb(Theme.highlight(), shift);
    }

    /** A colour that goes well with {@code rgb}, a little further along the rainbow. Greys stay grey. */
    static int partner(int rgb) {
        float[] hsb = java.awt.Color.RGBtoHSB(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, null);
        return java.awt.Color.HSBtoRGB(hsb[0] + 0.11f, hsb[1] * 0.85f, Math.min(1, hsb[2] * 1.1f)) & 0xFFFFFF;
    }

    /** The picked second colour, or one that suits the first while it is on automatic. */
    static int second(ColorSetting setting, int first, float shift) {
        return setting.isAuto() ? partner(first) : setting.rgb(first, shift + 0.25f);
    }

    /** Seconds for animations, precise for hours. */
    static double seconds() {
        return System.nanoTime() / 1e9 % 86_400;
    }

    static float turn(double turns) {
        return (float) (turns - Math.floor(turns));
    }

    static float hash(int n) {
        n = (n ^ 61) ^ (n >>> 16);
        n *= 9;
        n ^= n >>> 4;
        n *= 0x27d4eb2d;
        n ^= n >>> 15;
        return (n & 0xFFFFFF) / (float) 0x1000000;
    }
}
