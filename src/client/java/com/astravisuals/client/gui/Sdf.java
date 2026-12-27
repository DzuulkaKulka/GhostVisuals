package com.astravisuals.client.gui;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

/** GPU signed-distance-field shapes (port of BKClient's rect shader). */
public final class Sdf {

    private Sdf() {}

    public static final RenderPipeline PIPELINE = RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath("astravisuals", "pipeline/sdf"))
            .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
            .withVertexShader(Identifier.fromNamespaceAndPath("astravisuals", "core/sdf"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("astravisuals", "core/sdf"))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withVertexBinding(0, DefaultVertexFormat.ENTITY)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build();

    private static final RenderPipeline HUMP = RenderPipeline.builder()
            .withShaderDefine("HUMP", 1)
            .withLocation(Identifier.fromNamespaceAndPath("astravisuals", "pipeline/sdf_hump"))
            .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
            .withVertexShader(Identifier.fromNamespaceAndPath("astravisuals", "core/sdf"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("astravisuals", "core/sdf"))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withVertexBinding(0, DefaultVertexFormat.ENTITY)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build();

    private static final RenderPipeline SOLID = RenderPipeline.builder()
            .withShaderDefine("SOLID", 1)
            .withLocation(Identifier.fromNamespaceAndPath("astravisuals", "pipeline/sdf_solid"))
            .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
            .withVertexShader(Identifier.fromNamespaceAndPath("astravisuals", "core/sdf"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("astravisuals", "core/sdf"))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withVertexBinding(0, DefaultVertexFormat.ENTITY)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build();

    private static final RenderPipeline SOLID_HUMP = RenderPipeline.builder()
            .withShaderDefine("SOLID", 1)
            .withShaderDefine("HUMP", 1)
            .withLocation(Identifier.fromNamespaceAndPath("astravisuals", "pipeline/sdf_solid_hump"))
            .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
            .withVertexShader(Identifier.fromNamespaceAndPath("astravisuals", "core/sdf"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("astravisuals", "core/sdf"))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withVertexBinding(0, DefaultVertexFormat.ENTITY)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build();

    /** Packs the hill under a panel into the radius value the HUMP shaders read. */
    static int humpData(float bumpHalf, float depth) {
        return (Math.clamp(Math.round(bumpHalf * 2f), 0, 255) << 7) | Math.clamp(Math.round(depth * 8f), 0, 127);
    }

    /** A panel of height {@code h} (hill included) with a soft bump of the given depth centred under it. */
    public static void hump(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float bumpHalf,
                            float depth, float border, float blur, int color) {
        hump(ctx, x, y, w, h, bumpHalf, depth, border, blur, color, -1);
    }

    /** {@link #hump} as an opaque slab lit from above; {@code glow} is the colour of that light. */
    static void solidHump(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float bumpHalf,
                          float depth, int color, int glow) {
        hump(ctx, x, y, w, h, bumpHalf, depth, 0f, 0f, color, glow & 0xFFFFFF);
    }

    private static void hump(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float bumpHalf,
                             float depth, float border, float blur, int color, int glow) {
        if (w <= 0f || h <= depth || (color >>> 24) < 6) return;
        if (border > 0f) border = Math.max(border, px(ctx));
        float pad = blur + 2f;
        float x0 = x - pad, y0 = y - pad, x1 = x + w + pad, y1 = y + h + pad;
        float cx = x + w / 2f, cy = y + h / 2f;
        Matrix3x2f pose = new Matrix3x2f(ctx.pose());
        ScreenRectangle bounds = clip(ctx, pose, x0, y0, x1 - x0, y1 - y0);
        if (bounds == null) return;
        float[] px = {x0, x0, x1, x1};
        float[] py = {y0, y1, y1, y0};
        float[] lx = {x0 - cx, x0 - cx, x1 - cx, x1 - cx};
        float[] ly = {y0 - cy, y1 - cy, y1 - cy, y0 - cy};
        submit(ctx, new State(glow < 0 ? HUMP : SOLID_HUMP, pose, px, py, lx, ly, new int[]{color, color, color, color}, w / 2f, h / 2f,
                humpData(bumpHalf, depth) / 16f, border, blur, glow, ctx.scissorStack.peek(), bounds));
    }

    /** Size of one physical screen pixel in the current local (design) units. */
    public static float px(GuiGraphicsExtractor ctx) {
        float scale = Math.max(0.01f, Math.abs(ctx.pose().m00()));
        float gui = Math.max(1, net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale());
        return 1f / (scale * gui);
    }

    private static float snap(GuiGraphicsExtractor ctx, float v, boolean horizontal) {
        var pose = ctx.pose();
        if (Math.abs(pose.m01()) > 1e-4f || Math.abs(pose.m10()) > 1e-4f) return v;
        float m = horizontal ? pose.m00() : pose.m11();
        float t = horizontal ? pose.m20() : pose.m21();
        if (Math.abs(m) < 1e-4f) return v;
        float gui = Math.max(1, net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale());
        float dev = Math.round((m * v + t) * gui);
        return (dev / gui - t) / m;
    }

    /** Bounds of a local-space rectangle after pose and scissor; null when fully clipped. */
    static ScreenRectangle clip(GuiGraphicsExtractor ctx, Matrix3x2f pose,
                                float x, float y, float w, float h) {
        ScreenRectangle raw = new ScreenRectangle(
                (int) Math.floor(x), (int) Math.floor(y),
                (int) Math.ceil(w) + 1, (int) Math.ceil(h) + 1);
        ScreenRectangle bounds = raw.transformMaxBounds(pose);
        ScreenRectangle scissor = ctx.scissorStack.peek();
        return scissor == null ? bounds : scissor.intersection(bounds);
    }

    /**
     * @param border >0 draws only an inward ring of that thickness
     * @param blur   >0 draws a soft shadow falloff instead of a hard edge
     */
    public static void draw(GuiGraphicsExtractor ctx, float x, float y, float w, float h,
                            float radius, float border, float blur, int top, int bottom) {
        draw(ctx, x, y, w, h, radius, border, blur, top, bottom, blur + 2f);
    }

    /** Paints everything *outside* the rounded rect (used to round the corners of square images). */
    public static void cutout(GuiGraphicsExtractor ctx, float x, float y, float w, float h,
                              float radius, int color, float pad) {
        draw(ctx, x, y, w, h, radius, -1f, 0f, color, color, pad);
    }

    /** Rect filled with a left-to-right colour gradient. */
    public static void drawH(GuiGraphicsExtractor ctx, float x, float y, float w, float h,
                             float radius, int left, int right) {
        drawCols(ctx, x, y, w, h, radius, 0f, 0f, new int[]{left, left, right, right}, 2f);
    }

    /** One rounded rect filled with a smooth left-to-right gradient through evenly spaced colour stops. */
    public static void drawStops(GuiGraphicsExtractor ctx, float x, float y, float w, float h,
                                 float radius, int[] stops) {
        float right = snap(ctx, x + w, true), bottom = snap(ctx, y + h, false);
        x = snap(ctx, x, true);
        y = snap(ctx, y, false);
        w = right - x;
        h = bottom - y;
        if (w <= 0f || h <= 0f || (stops[0] >>> 24) < 6) return;

        float pad = 2f, r = Math.max(0f, Math.min(radius, Math.min(w, h) / 2f));
        float cx = x + w / 2f, cy = y + h / 2f;
        Matrix3x2f pose = new Matrix3x2f(ctx.pose());
        int n = stops.length - 1;
        // slices of the same shape: flat caps for the soft edge, then one quad between each pair of stops
        for (int i = -1; i <= n; i++) {
            float a = i < 0 ? x - pad : x + w * i / n;
            float b = i < 0 ? x : i == n ? x + w + pad : x + w * (i + 1) / n;
            int from = stops[Math.max(0, i)], to = stops[Math.min(n, i + 1)];
            ScreenRectangle bounds = clip(ctx, pose, a, y - pad, b - a, h + pad * 2f);
            if (bounds == null) continue;
            float[] px = {a, a, b, b};
            float[] py = {y - pad, y + h + pad, y + h + pad, y - pad};
            float[] lx = {a - cx, a - cx, b - cx, b - cx};
            float[] ly = {py[0] - cy, py[1] - cy, py[2] - cy, py[3] - cy};
            submit(ctx, new State(PIPELINE, pose, px, py, lx, ly, new int[]{from, from, to, to}, w / 2f, h / 2f, r, 0f, 0f, -1,
                    ctx.scissorStack.peek(), bounds));
        }
    }

    private static void draw(GuiGraphicsExtractor ctx, float x, float y, float w, float h,
                             float radius, float border, float blur, int top, int bottom, float pad) {
        drawCols(ctx, x, y, w, h, radius, border, blur, new int[]{top, bottom, bottom, top}, pad);
    }

    /** An opaque slab lit from above; {@code glow} is the colour of that light. */
    static void solid(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float radius, int color, int glow) {
        drawCols(ctx, x, y, w, h, radius, 0f, 0f, new int[]{color, color, color, color}, 2f, glow & 0xFFFFFF);
    }

    private static void drawCols(GuiGraphicsExtractor ctx, float x, float y, float w, float h,
                                 float radius, float border, float blur, int[] col, float pad) {
        drawCols(ctx, x, y, w, h, radius, border, blur, col, pad, -1);
    }

    private static void drawCols(GuiGraphicsExtractor ctx, float x, float y, float w, float h,
                                 float radius, float border, float blur, int[] col, float pad, int glow) {
        if (border > 0f) border = Math.max(border, px(ctx));
        if (w <= 0f || h <= 0f) return;
        if (blur <= 0f) {
            // Snap edges to physical pixels so 1px borders and fills are crisp, not smeared over two rows.
            float x1 = snap(ctx, x + w, true), y1 = snap(ctx, y + h, false);
            x = snap(ctx, x, true);
            y = snap(ctx, y, false);
            w = x1 - x;
            h = y1 - y;
            if (w <= 0f || h <= 0f) return;
        }
        // Near-invisible shapes still cost an 8-bit blend and leave faint edge lines; skip them.
        if ((col[0] >>> 24) < 6 && (col[2] >>> 24) < 6) return;

        float r = Math.max(0f, Math.min(radius, Math.min(w, h) / 2f));
        float x0 = x - pad, y0 = y - pad, x1 = x + w + pad, y1 = y + h + pad;
        float cx = x + w / 2f, cy = y + h / 2f;

        Matrix3x2f pose = new Matrix3x2f(ctx.pose());
        ScreenRectangle bounds = clip(ctx, pose, x0, y0, x1 - x0, y1 - y0);
        if (bounds == null) return;

        float[] px = {x0, x0, x1, x1};
        float[] py = {y0, y1, y1, y0};
        float[] lx = {x0 - cx, x0 - cx, x1 - cx, x1 - cx};
        float[] ly = {y0 - cy, y1 - cy, y1 - cy, y0 - cy};
        submit(ctx, new State(glow < 0 ? PIPELINE : SOLID, pose, px, py, lx, ly, col, w / 2f, h / 2f, r, border, blur, glow,
                ctx.scissorStack.peek(), bounds));
    }

    /** Anti-aliased capsule (round-capped line) of the given width. */
    public static void line(GuiGraphicsExtractor ctx, float ax, float ay, float bx, float by,
                            float width, int color) {
        if ((color >>> 24) == 0 || width <= 0f) return;
        float dx = bx - ax, dy = by - ay;
        float len = (float) Math.hypot(dx, dy);
        float ux = len < 1e-4f ? 1f : dx / len;
        float uy = len < 1e-4f ? 0f : dy / len;
        float nx = -uy, ny = ux;

        float hw = width / 2f;
        float hl = len / 2f + hw;
        float pad = 1.5f;
        float el = hl + pad, ew = hw + pad;
        float cx = (ax + bx) / 2f, cy = (ay + by) / 2f;

        float[] px = new float[4], py = new float[4], lx = new float[4], ly = new float[4];
        float[][] corner = {{-el, -ew}, {-el, ew}, {el, ew}, {el, -ew}};
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            lx[i] = corner[i][0];
            ly[i] = corner[i][1];
            px[i] = cx + ux * lx[i] + nx * ly[i];
            py[i] = cy + uy * lx[i] + ny * ly[i];
            minX = Math.min(minX, px[i]);
            maxX = Math.max(maxX, px[i]);
            minY = Math.min(minY, py[i]);
            maxY = Math.max(maxY, py[i]);
        }

        Matrix3x2f pose = new Matrix3x2f(ctx.pose());
        ScreenRectangle bounds = clip(ctx, pose, minX, minY, maxX - minX, maxY - minY);
        if (bounds == null) return;

        int[] col = {color, color, color, color};
        submit(ctx, new State(PIPELINE, pose, px, py, lx, ly, col, hl, hw, hw, 0f, 0f, -1, ctx.scissorStack.peek(), bounds));
    }

    private static void submit(GuiGraphicsExtractor ctx, State state) {
        ctx.guiRenderState.addGuiElement(state);
    }

    private record State(RenderPipeline pipeline, Matrix3x2fc pose, float[] px, float[] py, float[] lx, float[] ly, int[] col,
                         float halfW, float halfH, float radius, float border, float blur, int glow,
                         ScreenRectangle scissorArea, ScreenRectangle bounds)
            implements GuiElementRenderState {

        @Override
        public void buildVertices(VertexConsumer vc) {
            int hw = Math.round(halfW * 16f);
            int hh = Math.round(halfH * 16f);
            int rr = Math.round(radius * 16f);
            int bw = Math.round(border * 16f);
            // a slab has no blur, there the normal carries its light
            float nx = glow < 0 ? Math.min(blur / 32f, 1f) : (glow >> 16 & 255) / 255f;
            float ny = glow < 0 ? 0f : (glow >> 8 & 255) / 255f;
            float nz = glow < 0 ? 0f : (glow & 255) / 255f;

            for (int i = 0; i < 4; i++) {
                vc.addVertexWith2DPose(pose, px[i], py[i])
                        .setColor(col[i])
                        .setUv(lx[i], ly[i])
                        .setUv1(hw, hh)
                        .setUv2(rr, bw)
                        .setNormal(nx, ny, nz);
            }
        }

        @Override
        public TextureSetup textureSetup() {
            return TextureSetup.noTexture();
        }
    }
}
