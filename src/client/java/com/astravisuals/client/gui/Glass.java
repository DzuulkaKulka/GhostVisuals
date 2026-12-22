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

    public static final RenderPipeline PIPELINE = pipeline("glass").build();
    private static final RenderPipeline MENU = pipeline("menu_glass").withShaderDefine("ZOOM_MENU", 1).build();
    private static final RenderPipeline FROST = pipeline("frost_glass").withShaderDefine("FROST", 1).build();
    private static final RenderPipeline LIQUID = pipeline("liquid_v2").withShaderDefine("LIQUID_V2", 1).build();
    private static final RenderPipeline MENU_HUMP = pipeline("menu_glass_hump").withShaderDefine("ZOOM_MENU", 1)
            .withShaderDefine("HUMP", 1).build();
    private static final RenderPipeline FROST_HUMP = pipeline("frost_glass_hump").withShaderDefine("FROST", 1)
            .withShaderDefine("HUMP", 1).build();
    private static final RenderPipeline LIQUID_HUMP = pipeline("liquid_v2_hump").withShaderDefine("LIQUID_V2", 1)
            .withShaderDefine("HUMP", 1).build();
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
     * @param tint      colour mixed over the glass; its alpha is the tint strength
     * @param alpha     overall opacity (for fades)
     * @param blur      blur radius in screen pixels (0..32)
     * @param thickness refracting rim width in GUI units
     */
    public static void draw(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float radius,
                            int tint, float alpha, float blur, float thickness) {
        draw(ctx, x, y, w, h, radius, tint, alpha, blur, thickness, 0f, PIPELINE);
    }

    /** @param lens 0..1, magnifies the middle like a drop of liquid (used while the menu forms) */
    public static void menu(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float radius,
                            int tint, float alpha, float blur, float thickness, float lens) {
        draw(ctx, x, y, w, h, radius, tint, alpha, blur, thickness, lens, MENU);
    }

    public static void hud(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float radius,
                           float alpha) {
        float bevel = Math.clamp(Math.min(w, h) * 0.38f, 0.5f, 22f);
        menu(ctx, x, y, w, h, radius, tint(.52f), alpha, 14f, bevel, 0f);
    }

    /** {@link #hud} with a soft hill under the panel; {@code h} includes the hill. */
    public static void hudHump(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float bumpHalf,
                               float depth, float alpha) {
        float bevel = Math.clamp(Math.min(w, h - depth) * 0.38f, 0.5f, 22f);
        draw(ctx, x, y, w, h, Sdf.humpData(bumpHalf, depth) / 16f, tint(.52f), alpha, 14f, bevel, 0f, MENU_HUMP);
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
        Sdf.hump(ctx, x, y, w, h, bumpHalf, depth, 0f, 0f, Theme.mulAlpha(solidEdge(), alpha));
        Sdf.hump(ctx, x + .7f, y + .7f, w - 1.4f, h - 1.4f, bumpHalf - .7f, depth, 0f, 0f,
                Theme.mulAlpha(solidFill(), alpha));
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

    /** The "Solid" background: fully opaque, with a crisp hairline so panels keep their edge. */
    public static void solid(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float radius,
                             float alpha) {
        RenderUtils.rounded(ctx, x, y, w, h, radius, Theme.mulAlpha(solidEdge(), alpha));
        float inset = .7f;
        RenderUtils.rounded(ctx, x + inset, y + inset, w - inset * 2f, h - inset * 2f,
                Math.max(0f, radius - inset), Theme.mulAlpha(solidFill(), alpha));
    }

    public static int solidFill() {
        return Theme.isMono() ? 0xFF141416 : Theme.mix(0xFF141416, Theme.accent(), 0.08f) | 0xFF000000;
    }

    private static int solidEdge() {
        return Theme.isMono() ? 0xFF37373C : Theme.mix(0xFF37373C, Theme.accent(), 0.22f) | 0xFF000000;
    }

    // The monochrome sheet only needs one tint channel. RG carry the smoothed light position.
    static void sheet(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float radius,
                      int tint, float alpha, float blur, float thickness, float lens, float lightX, float lightY) {
        int data = (tint & 0xFF0000FF) | (Math.round(lightX * 255f) << 16) | (Math.round(lightY * 255f) << 8);
        draw(ctx, x, y, w, h, radius, data, alpha, blur, thickness, lens, MENU);
    }

    private static void draw(GuiGraphicsExtractor ctx, float x, float y, float w, float h, float radius,
                            int tint, float alpha, float blur, float thickness, float lens, RenderPipeline pipeline) {
        if (!available() || alpha <= 0.004f) return;
        boolean hump = pipeline == MENU_HUMP;
        if ((pipeline == MENU || hump) && GlassOptics.active()) {
            GlassOptics optics = GlassOptics.current;
            pipeline = hump ? LIQUID_HUMP : LIQUID;
            thickness = Math.min(Math.min(w, h) * .46f, thickness * optics.thickness.get() * .01f);
            blur *= optics.blur.get() * .01f;
            lens = optics.refraction.get() * .01f;
            tint = (tint & 0xFF000000) | optics.light();
        }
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
