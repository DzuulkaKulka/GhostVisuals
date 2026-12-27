package com.astravisuals.client.gui;

import com.astravisuals.client.module.modules.visuals.GlassOptics;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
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

/**
 * Liquid-glass rounded rectangle: blurs and refracts the world behind it ({@link GlassBackdrop}), with
 * chromatic dispersion and a fresnel rim. The optics follow ReGlass by RedxAx (MIT licensed).
 */
public final class Glass {

    private Glass() {}

    private static final RenderPipeline LIQUID = pipeline("liquid_glass").build();
    private static final RenderPipeline FROST = pipeline("frost_glass").withShaderDefine("FROST", 1).build();
    private static final RenderPipeline FROST_HUMP = pipeline("frost_glass_hump").withShaderDefine("FROST", 1)
            .withShaderDefine("HUMP", 1).build();
    private static final RenderPipeline LIQUID_HUMP = pipeline("liquid_glass_hump").withShaderDefine("HUMP", 1).build();
    static final float BLUR = 24f, TINT = 0.61f;

    static int tint(float strength) {
        int base = Theme.isMono() ? 0x090909 : Theme.mix(0xFF090909, Theme.accent(), 0.13f);
        return (Math.round(255f * strength) << 24) | (base & 0xFFFFFF);
    }

    private static RenderPipeline.Builder pipeline(String name) {
        return RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath("astravisuals", "pipeline/" + name))
            .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
            .withVertexShader(Identifier.fromNamespaceAndPath("astravisuals", "core/glass"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("astravisuals", "core/glass"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withVertexBinding(0, DefaultVertexFormat.ENTITY)
            .withPrimitiveTopology(PrimitiveTopology.QUADS);
    }

    /** @return false when no backdrop is available (caller should draw a fallback). */
    public static boolean available() {
        return GlassBackdrop.view() != null;
    }

    /**
     * @param tint      its alpha is how much the panel is darkened
     * @param alpha     overall opacity (for fades)
     * @param blur      blur radius in screen pixels (0..32), scaled by the Blur slider
     * @param thickness refracting rim width in GUI units, scaled by the Thickness slider
     */
    public static void menu(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float radius,
                            int tint, float alpha, float blur, float thickness) {
        liquid(ctx, x, y, w, h, radius, tint, alpha, blur, thickness, LIQUID);
    }

    public static void hud(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float radius,
                           float alpha) {
        float bevel = Math.clamp(Math.min(w, h) * 0.38f, 0.5f, 22f);
        menu(ctx, x, y, w, h, radius, tint(.52f), alpha, 14f, bevel);
    }

    /** {@link #hud} with a soft hill under the panel; {@code h} includes the hill. */
    public static void hudHump(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float bumpHalf,
                               float depth, float alpha) {
        float bevel = Math.clamp(Math.min(w, h - depth) * 0.38f, 0.5f, 22f);
        liquid(ctx, x, y, w, h, Sdf.humpData(bumpHalf, depth) / 16f, tint(.52f), alpha, 14f, bevel, LIQUID_HUMP);
    }

    public static void frostHump(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float bumpHalf,
                                 float depth, float alpha, float strength) {
        if (!GlassBackdrop.ready()) {
            Sdf.hump(ctx, x, y, w, h, bumpHalf, depth, 0f, 0f, Theme.withAlpha(0xFF101014, .80f * alpha));
            return;
        }
        draw(ctx, x, y, w, h, Sdf.humpData(bumpHalf, depth) / 16f, tint(strength), alpha, 32f, 1f, 0f, FROST_HUMP);
        Sdf.hump(ctx, x, y, w, h, bumpHalf, depth, .5f, 0f, Theme.withAlpha(0xFFFFFFFF, .11f * alpha));
    }

    public static void solidHump(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float bumpHalf,
                                 float depth, float alpha) {
        Sdf.solidHump(ctx, x, y, w, h, bumpHalf, depth, Theme.mulAlpha(solidFill(), alpha), solidGlow(1f));
    }

    /**
     * The "Blur" background: flat frosted glass, a wide even blur under a dark tint. No refraction,
     * which is what sets it apart from liquid glass.
     */
    public static void frost(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float radius,
                             float alpha, float strength) {
        if (!GlassBackdrop.ready()) {
            RenderUtils.rounded(ctx, x, y, w, h, radius, Theme.withAlpha(0xFF101014, .80f * alpha));
            return;
        }
        draw(ctx, x, y, w, h, radius, tint(strength), alpha, 32f, 1f, 0f, FROST);
        RenderUtils.border(ctx, x, y, w, h, radius, Theme.withAlpha(0xFFFFFFFF, .11f * alpha));
    }

    /**
     * The "Solid" background: fully opaque, but not flat. Graphite lit from above, with the accent colour
     * in its light and a bright top edge.
     */
    public static void solid(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float radius,
                             float alpha) {
        Sdf.solid(ctx, x, y, w, h, radius, Theme.mulAlpha(solidFill(), alpha), solidGlow(1f));
    }

    /** A tile raised above {@link #solid}: brighter under the mouse, in the accent colour while on. */
    public static void solidCard(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float radius,
                                 float hover, float on, float alpha) {
        int accent = solidGlow(1f);
        int base = Theme.mix(Theme.mix(0xFF1E1E22, accent, Theme.isMono() ? 0f : .05f), accent, .09f * on);
        base = Theme.mix(base, 0xFFFFFFFF, .035f * hover) | 0xFF000000;
        RenderUtils.shadow(ctx, x, y + 1.5f, w, h, radius, 7, 0, alpha * (.34f + .12f * hover));
        Sdf.solid(ctx, x, y, w, h, radius, Theme.mulAlpha(base, alpha), solidGlow(.3f + .5f * on + .15f * hover));
    }

    public static int solidFill() {
        return Theme.isMono() ? 0xFF141416 : Theme.mix(0xFF141416, Theme.accent(), 0.07f) | 0xFF000000;
    }

    /** What {@link #solid} looks like at the given height (0 top, 1 bottom), for fades drawn over it. */
    public static int solidFillAt(float t) {
        t = Math.clamp(t, 0f, 1f);
        float k = 1.42f - .58f * t * t * (3f - 2f * t);
        int c = solidFill();
        return 0xFF000000 | shade(c >> 16 & 255, k) << 16 | shade(c >> 8 & 255, k) << 8 | shade(c & 255, k);
    }

    private static int shade(int channel, float k) {
        return Math.clamp(Math.round(channel * k), 0, 255);
    }

    private static int solidGlow(float strength) {
        return Theme.mix(0xFF000000, Theme.isMono() ? 0xFF6B6B75 : Theme.accent(), strength) | 0xFF000000;
    }

    private static void liquid(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float radius,
                               int tint, float alpha, float blur, float thickness, RenderPipeline pipeline) {
        GlassOptics optics = GlassOptics.current;
        draw(ctx, x, y, w, h, radius, (tint & 0xFF000000) | optics.light(), alpha, blur * optics.blur.get() * .01f,
                Math.min(Math.min(w, h) * .46f, thickness * optics.thickness.get() * .01f),
                optics.refraction.get() * .01f, pipeline);
    }

    private static void draw(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float radius,
                            int tint, float alpha, float blur, float thickness, float lens, RenderPipeline pipeline) {
        if (!available() || alpha <= 0.004f) return;
        float pad = 1.5f;
        Matrix3x2f pose = new Matrix3x2f(ctx.pose());
        ScreenRectangle bounds = Sdf.clip(ctx, pose, x - pad, y - pad, w + pad * 2f, h + pad * 2f);
        if (bounds == null) return;
        TextureSetup setup = TextureSetup.singleTexture(GlassBackdrop.view(),
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
        float tintA = ((tint >>> 24) & 0xFF) / 255f;
        int color = (Math.round(Math.max(0f, Math.min(1f, alpha)) * 255f) << 24) | (tint & 0xFFFFFF);
        ctx.guiRenderState.addGuiElement(new State(pose, x, y, w, h, radius, thickness, pad, color,
                Math.min(1f, blur / 32f), tintA, Math.max(0f, Math.min(1f, lens)), setup, ctx.scissorStack.peek(), bounds, pipeline));
    }

    private record State(Matrix3x2fc pose, float x, float y, float w, float h, float radius, float thickness,
                         float pad, int color, float blur, float tintA, float lens, TextureSetup textureSetup,
                         ScreenRectangle scissorArea, ScreenRectangle bounds, RenderPipeline pipeline) implements GuiElementRenderState {

        @Override
        public void buildVertices(VertexConsumer vc) {
            float x0 = x - pad, y0 = y - pad, x1 = x + w + pad, y1 = y + h + pad;
            float cx = x + w / 2f, cy = y + h / 2f;
            int hw = Math.round(w / 2f * 16f);
            int hh = Math.round(h / 2f * 16f);
            int rr = Math.round(radius * 16f);
            int th = Math.round(thickness * 16f);
            vertex(vc, x0, y0, x0 - cx, y0 - cy, hw, hh, rr, th);
            vertex(vc, x0, y1, x0 - cx, y1 - cy, hw, hh, rr, th);
            vertex(vc, x1, y1, x1 - cx, y1 - cy, hw, hh, rr, th);
            vertex(vc, x1, y0, x1 - cx, y0 - cy, hw, hh, rr, th);
        }

        private void vertex(VertexConsumer vc, float px, float py, float lx, float ly, int hw, int hh, int rr, int th) {
            vc.addVertexWith2DPose(pose, px, py)
                    .setColor(color)
                    .setUv(lx, ly)
                    .setUv1(hw, hh)
                    .setUv2(rr, th)
                    .setNormal(blur, tintA, lens);
        }

    }
}
