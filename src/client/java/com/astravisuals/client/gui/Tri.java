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

/** Flat-colour anti-aliased triangles (used for solid shapes such as the China hat). */
public final class Tri {

    private Tri() {}

    public static final RenderPipeline PIPELINE = RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath("astravisuals", "pipeline/tri"))
            .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
            .withVertexShader(Identifier.fromNamespaceAndPath("astravisuals", "core/tri"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("astravisuals", "core/tri"))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withVertexBinding(0, DefaultVertexFormat.ENTITY)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build();

    public static void draw(GuiGraphicsExtractor ctx, float x0, float y0, float x1, float y1,
                            float x2, float y2, int color) {
        draw(ctx, x0, y0, x1, y1, x2, y2, color, color, color);
    }

    /** Triangle with a colour per corner (interpolated). */
    public static void draw(GuiGraphicsExtractor ctx, float x0, float y0, float x1, float y1,
                            float x2, float y2, int c0, int c1, int c2) {
        if ((c0 >>> 24) == 0 && (c1 >>> 24) == 0 && (c2 >>> 24) == 0) return;
        float minX = Math.min(x0, Math.min(x1, x2)) - 2f;
        float minY = Math.min(y0, Math.min(y1, y2)) - 2f;
        float maxX = Math.max(x0, Math.max(x1, x2)) + 2f;
        float maxY = Math.max(y0, Math.max(y1, y2)) + 2f;

        Matrix3x2f pose = new Matrix3x2f(ctx.pose());
        ScreenRectangle bounds = Sdf.clip(ctx, pose, minX, minY, maxX - minX, maxY - minY);
        if (bounds == null) return;
        ctx.guiRenderState.addGuiElement(new State(pose, x0, y0, x1, y1, x2, y2, c0, c1, c2, ctx.scissorStack.peek(), bounds));
    }

    private record State(Matrix3x2fc pose, float x0, float y0, float x1, float y1, float x2, float y2,
                         int c0, int c1, int c2,
                         ScreenRectangle scissorArea, ScreenRectangle bounds) implements GuiElementRenderState {

        @Override
        public void buildVertices(VertexConsumer vc) {
            // a quad whose last two corners coincide = a triangle; UV0 carries the barycentric coordinates
            vertex(vc, x0, y0, 0f, 0f, c0);
            vertex(vc, x1, y1, 1f, 0f, c1);
            vertex(vc, x2, y2, 0f, 1f, c2);
            vertex(vc, x2, y2, 0f, 1f, c2);
        }

        private void vertex(VertexConsumer vc, float x, float y, float u, float v, int color) {
            vc.addVertexWith2DPose(pose, x, y)
                    .setColor(color)
                    .setUv(u, v)
                    .setUv1(0, 0)
                    .setUv2(0, 0)
                    .setNormal(0f, 0f, 0f);
        }

        @Override
        public RenderPipeline pipeline() {
            return PIPELINE;
        }

        @Override
        public TextureSetup textureSetup() {
            return TextureSetup.noTexture();
        }
    }
}
