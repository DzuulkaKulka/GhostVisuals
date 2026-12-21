package com.astravisuals.client.gui;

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

/** Draws a convex polygon textured with {@link ShardSnapshot}; texture coordinates follow the polygon's ORIGINAL position. */
public final class ShardDraw {

    private ShardDraw() {}

    public static final RenderPipeline PIPELINE = RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath("astravisuals", "pipeline/shard"))
            .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
            .withVertexShader(Identifier.fromNamespaceAndPath("astravisuals", "core/shard"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("astravisuals", "core/shard"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withVertexBinding(0, DefaultVertexFormat.ENTITY)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build();

    /**
     * @param pos   current screen positions (x,y pairs)
     * @param uv    snapshot coordinates (u,v pairs, v already flipped)
     * @param alpha 0..1 opacity
     * @param shade 0..1 brightness multiplier
     */
    public static void draw(GuiGraphicsExtractor ctx, float[] pos, float[] uv, int n, float alpha, float shade) {
        if (alpha <= 0.004f || n < 3 || ShardSnapshot.view() == null) return;
        float minX = Float.MAX_VALUE, minY = Float.MAX_VALUE, maxX = -Float.MAX_VALUE, maxY = -Float.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            minX = Math.min(minX, pos[i * 2]);
            maxX = Math.max(maxX, pos[i * 2]);
            minY = Math.min(minY, pos[i * 2 + 1]);
            maxY = Math.max(maxY, pos[i * 2 + 1]);
        }
        Matrix3x2f pose = new Matrix3x2f(ctx.pose());
        ScreenRectangle bounds = Sdf.clip(ctx, pose, minX - 1f, minY - 1f, maxX - minX + 2f, maxY - minY + 2f);
        if (bounds == null) return;
        TextureSetup setup = TextureSetup.singleTexture(ShardSnapshot.view(),
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));
        int a = Math.round(Math.max(0f, Math.min(1f, alpha)) * 255f);
        int c = Math.round(Math.max(0f, Math.min(1f, shade)) * 255f);
        int color = (a << 24) | (c << 16) | (c << 8) | c;
        ctx.guiRenderState.addGuiElement(new State(pose, pos.clone(), uv.clone(), n, color, setup,
                ctx.scissorStack.peek(), bounds));
    }

    private record State(Matrix3x2fc pose, float[] pos, float[] uv, int n, int color, TextureSetup textureSetup,
                         ScreenRectangle scissorArea, ScreenRectangle bounds) implements GuiElementRenderState {

        @Override
        public void buildVertices(VertexConsumer vc) {
            // fan of quads whose last two corners coincide = triangles
            for (int j = 1; j < n - 1; j++) {
                vertex(vc, 0);
                vertex(vc, j);
                vertex(vc, j + 1);
                vertex(vc, j + 1);
            }
        }

        private void vertex(VertexConsumer vc, int i) {
            vc.addVertexWith2DPose(pose, pos[i * 2], pos[i * 2 + 1])
                    .setColor(color)
                    .setUv(uv[i * 2], uv[i * 2 + 1])
                    .setUv1(0, 0)
                    .setUv2(0, 0)
                    .setNormal(0f, 0f, 0f);
        }

        @Override
        public RenderPipeline pipeline() {
            return PIPELINE;
        }
    }
}
