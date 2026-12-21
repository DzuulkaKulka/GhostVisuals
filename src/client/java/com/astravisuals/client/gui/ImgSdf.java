package com.astravisuals.client.gui;

import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

/** Draws a whole texture (e.g. an album cover) as a smooth, anti-aliased rounded square. */
public final class ImgSdf {

    private ImgSdf() {}

    public static final RenderPipeline PIPELINE = RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath("astravisuals", "pipeline/img"))
            .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
            .withVertexShader(Identifier.fromNamespaceAndPath("astravisuals", "core/img"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("astravisuals", "core/img"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withVertexBinding(0, DefaultVertexFormat.ENTITY)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build();

    public static void draw(GuiGraphicsExtractor ctx, Identifier tex, float x, float y, float w, float h,
                            float radius, int tint) {
        AbstractTexture texture = Minecraft.getInstance().getTextureManager().getTexture(tex);
        TextureSetup setup = TextureSetup.singleTexture(texture.getTextureView(),
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));

        float pad = 1.5f;
        Matrix3x2f pose = new Matrix3x2f(ctx.pose());
        ScreenRectangle bounds = Sdf.clip(ctx, pose, x - pad, y - pad, w + pad * 2f, h + pad * 2f);
        if (bounds == null) return;
        ctx.guiRenderState.addGuiElement(new State(pose, x, y, w, h, radius, pad, tint, setup,
                ctx.scissorStack.peek(), bounds));
    }

    private record State(Matrix3x2fc pose, float x, float y, float w, float h, float radius, float pad, int color,
                         TextureSetup textureSetup, ScreenRectangle scissorArea,
                         ScreenRectangle bounds) implements GuiElementRenderState {

        @Override
        public void buildVertices(VertexConsumer vc) {
            float x0 = x - pad, y0 = y - pad, x1 = x + w + pad, y1 = y + h + pad;
            float cx = x + w / 2f, cy = y + h / 2f;
            int hw = Math.round(w / 2f * 16f);
            int hh = Math.round(h / 2f * 16f);
            int rr = Math.round(radius * 16f);

            vertex(vc, x0, y0, x0 - cx, y0 - cy, hw, hh, rr);
            vertex(vc, x0, y1, x0 - cx, y1 - cy, hw, hh, rr);
            vertex(vc, x1, y1, x1 - cx, y1 - cy, hw, hh, rr);
            vertex(vc, x1, y0, x1 - cx, y0 - cy, hw, hh, rr);
        }

        private void vertex(VertexConsumer vc, float px, float py, float lx, float ly, int hw, int hh, int rr) {
            vc.addVertexWith2DPose(pose, px, py)
                    .setColor(color)
                    .setUv(lx, ly)
                    .setUv1(hw, hh)
                    .setUv2(rr, 0)
                    .setNormal(0f, 0f, 0f);
        }

        @Override
        public RenderPipeline pipeline() {
            return PIPELINE;
        }
    }
}
