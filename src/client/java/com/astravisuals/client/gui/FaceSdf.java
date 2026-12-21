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
import net.minecraft.world.entity.player.PlayerSkin;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

/** Draws a player's face (with hat layer) as a smooth, anti-aliased rounded square. */
public final class FaceSdf {

    private FaceSdf() {}

    public static final RenderPipeline PIPELINE = RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath("astravisuals", "pipeline/face"))
            .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
            .withVertexShader(Identifier.fromNamespaceAndPath("astravisuals", "core/face"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("astravisuals", "core/face"))
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withVertexBinding(0, DefaultVertexFormat.ENTITY)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .build();

    public static void draw(GuiGraphicsExtractor ctx, PlayerSkin skin, float x, float y, float size,
                            float radius, int tint) {
        Identifier tex = skin.body().texturePath();
        AbstractTexture texture = Minecraft.getInstance().getTextureManager().getTexture(tex);
        TextureSetup setup = TextureSetup.singleTexture(texture.getTextureView(),
                RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR));

        float pad = 1.5f;
        Matrix3x2f pose = new Matrix3x2f(ctx.pose());
        ScreenRectangle bounds = Sdf.clip(ctx, pose, x - pad, y - pad, size + pad * 2f, size + pad * 2f);
        if (bounds == null) return;
        ScreenRectangle scissor = ctx.scissorStack.peek();

        for (int layer = 0; layer < 2; layer++) {
            ctx.guiRenderState.addGuiElement(new State(pose, x, y, size, radius, pad, tint, layer, setup, scissor, bounds));
        }
    }

    private record State(Matrix3x2fc pose, float x, float y, float size, float radius, float pad, int color,
                         int layer, TextureSetup textureSetup, ScreenRectangle scissorArea,
                         ScreenRectangle bounds) implements GuiElementRenderState {

        @Override
        public void buildVertices(VertexConsumer vc) {
            float x0 = x - pad, y0 = y - pad, x1 = x + size + pad, y1 = y + size + pad;
            float cx = x + size / 2f, cy = y + size / 2f;
            int hs = Math.round(size / 2f * 16f);
            int rr = Math.round(radius * 16f);
            float flag = layer == 1 ? 1f / 32f * 2f : 0f; // blurRadius = Normal.x * 32 -> 2 for hat

            vertex(vc, x0, y0, x0 - cx, y0 - cy, hs, rr, flag);
            vertex(vc, x0, y1, x0 - cx, y1 - cy, hs, rr, flag);
            vertex(vc, x1, y1, x1 - cx, y1 - cy, hs, rr, flag);
            vertex(vc, x1, y0, x1 - cx, y0 - cy, hs, rr, flag);
        }

        private void vertex(VertexConsumer vc, float px, float py, float lx, float ly, int hs, int rr, float flag) {
            vc.addVertexWith2DPose(pose, px, py)
                    .setColor(color)
                    .setUv(lx, ly)
                    .setUv1(hs, hs)
                    .setUv2(rr, 0)
                    .setNormal(flag, 0f, 0f);
        }

        @Override
        public RenderPipeline pipeline() {
            return PIPELINE;
        }
    }
}
