package com.ghostvisuals.client.gui;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;

/** A slice of a ring with rounded corners and soft edges. */
public final class Ring {

    private static final float FEATHER = .5f;

    private Ring() {}

    /** From radius {@code r0} to {@code r1}, {@code half} radians to each side of {@code middle}; 0 is up, clockwise. */
    public static void slice(GuiGraphicsExtractor ctx, float cx, float cy, float r0, float r1, float middle, float half, float corner, int inner, int outer) {
        if ((inner >>> 24) == 0 && (outer >>> 24) == 0 || half <= 0 || r1 <= r0) return;
        Matrix3x2f pose = new Matrix3x2f(ctx.pose());
        ScreenRectangle bounds = Sdf.clip(ctx, pose, cx - r1 - 2, cy - r1 - 2, 2 * r1 + 4, 2 * r1 + 4);
        if (bounds == null) return;
        ctx.guiRenderState.addGuiElement(new State(pose, cx, cy, r0, r1, middle, half, corner, inner, outer, ctx.scissorStack.peek(), bounds));
    }

    private record State(Matrix3x2fc pose, float cx, float cy, float r0, float r1, float middle, float half, float corner, int inner, int outer,
                         ScreenRectangle scissorArea, ScreenRectangle bounds) implements GuiElementRenderState {

        @Override
        public void buildVertices(VertexConsumer vc) {
            int plain = Math.max(3, (int) Math.ceil(half * 2 * r1 / 5f)), round = corner > 0 ? 6 : 1;
            int n = plain + 2 * round;
            float cap = corner / r1;
            float[] a = null;
            for (int i = -1; i <= n + 1; i++) {
                float at; // how far along the arc, -half..half
                if (i < 0) at = -half - FEATHER / r1;
                else if (i > n) at = half + FEATHER / r1;
                else if (i < round) at = -half + cap * soft(i / (float) round);
                else if (i > n - round) at = half - cap * soft((n - i) / (float) round);
                else at = -half + cap + (2 * half - 2 * cap) * (i - round) / plain;
                float edge = Math.max(0, half - Math.abs(at)) * r1;
                float cut = corner <= 0 || edge >= corner ? 0 : corner - (float) Math.sqrt(corner * corner - (corner - edge) * (corner - edge));
                float[] b = {(float) Math.sin(middle + at), -(float) Math.cos(middle + at), r0 + cut, r1 - cut, i < 0 || i > n ? 0 : 1};
                if (a != null) {
                    strip(vc, a, b, a[2] - FEATHER, b[2] - FEATHER, a[2] + FEATHER, b[2] + FEATHER, 0, 1);
                    strip(vc, a, b, a[2] + FEATHER, b[2] + FEATHER, a[3] - FEATHER, b[3] - FEATHER, 1, 1);
                    strip(vc, a, b, a[3] - FEATHER, b[3] - FEATHER, a[3] + FEATHER, b[3] + FEATHER, 1, 0);
                }
                a = b;
            }
        }

        private static float soft(float t) {
            return 1 - (float) Math.cos(t * Math.PI / 2);
        }

        private void strip(VertexConsumer vc, float[] a, float[] b, float a0, float b0, float a1, float b1, float in, float out) {
            // against the clock: the pipeline does not draw the other side
            vertex(vc, a, a0, in);
            vertex(vc, b, b0, in);
            vertex(vc, b, b1, out);
            vertex(vc, a, a1, out);
        }

        private void vertex(VertexConsumer vc, float[] at, float r, float alpha) {
            int color = Theme.mulAlpha(Theme.mix(inner, outer, Math.clamp((r - r0) / (r1 - r0), 0f, 1f)), alpha * at[4]);
            vc.addVertexWith2DPose(pose, cx + at[0] * r, cy + at[1] * r)
                    .setColor(color)
                    .setUv(1 / 3f, 1 / 3f)
                    .setUv1(0, 0)
                    .setUv2(0, 0)
                    .setNormal(0f, 0f, 0f);
        }

        @Override
        public RenderPipeline pipeline() {
            return Tri.PIPELINE;
        }

        @Override
        public TextureSetup textureSetup() {
            return TextureSetup.noTexture();
        }
    }
}
