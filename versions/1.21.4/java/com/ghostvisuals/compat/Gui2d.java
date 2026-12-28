package com.ghostvisuals.compat;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import org.joml.Matrix3x2f;
import org.joml.Matrix3x2fc;
import org.joml.Matrix4f;

import java.util.Map;
import java.util.WeakHashMap;

/** The flat drawing of the newest game on top of the older one. */
public final class Gui2d {
    private static final Map<PoseStack, Pose> POSES = new WeakHashMap<>();

    private Gui2d() {}

    /** The movable paper: only moves, turns and scales in two directions. */
    public static final class Pose {
        private final java.lang.ref.WeakReference<PoseStack> held;

        private Pose(PoseStack to) {
            held = new java.lang.ref.WeakReference<>(to);
        }

        private PoseStack to() {
            return held.get();
        }

        public Pose pushMatrix() {
            to().pushPose();
            return this;
        }

        public Pose popMatrix() {
            to().popPose();
            return this;
        }

        public Pose translate(float x, float y) {
            to().translate(x, y, 0);
            return this;
        }

        public Pose scale(float x, float y) {
            to().scale(x, y, 1);
            return this;
        }

        public Pose scale(float by) {
            return scale(by, by);
        }

        public Pose rotate(float angle) {
            to().mulPose(Axis.ZP.rotation(angle));
            return this;
        }

        /** Back to the corner of the screen; the height above it stays. */
        public Pose identity() {
            PoseStack.Pose last = to().last();
            float z = last.pose().m32();
            last.pose().identity().m32(z);
            last.normal().identity();
            return this;
        }

        public Matrix3x2f copy() {
            Matrix4f m = to().last().pose();
            return new Matrix3x2f(m.m00(), m.m01(), m.m10(), m.m11(), m.m30(), m.m31());
        }

        public float m00() {
            return to().last().pose().m00();
        }

        public float m01() {
            return to().last().pose().m01();
        }

        public float m10() {
            return to().last().pose().m10();
        }

        public float m11() {
            return to().last().pose().m11();
        }

        public float m20() {
            return to().last().pose().m30();
        }

        public float m21() {
            return to().last().pose().m31();
        }
    }

    /** Where a point of the world is on the screen: -1..1 both ways, behind the eye when z is above 1. */
    public static net.minecraft.world.phys.Vec3 toScreen(net.minecraft.world.phys.Vec3 at) {
        var renderer = net.minecraft.client.Minecraft.getInstance().gameRenderer;
        var camera = renderer.getMainCamera();
        Matrix4f view = renderer.getProjectionMatrix(renderer.getFov(camera, 0, true))
                .mul(new Matrix4f().rotation(camera.rotation().conjugate(new org.joml.Quaternionf())));
        return new net.minecraft.world.phys.Vec3(view.transformProject(at.subtract(camera.getPosition()).toVector3f()));
    }

    public static Pose pose(GuiGraphics ctx) {
        return pose(ctx.pose());
    }

    public static PoseStack stack(GuiGraphics ctx) {
        return ctx.pose();
    }

    public static Pose pose(PoseStack stack) {
        return POSES.computeIfAbsent(stack, Pose::new);
    }

    public static Matrix3x2f matrix(GuiGraphics ctx) {
        return pose(ctx).copy();
    }

    public static VertexConsumer vertex(VertexConsumer vc, Matrix3x2fc m, float x, float y) {
        return vc.addVertex(m.m00() * x + m.m10() * y + m.m20(), m.m01() * x + m.m11() * y + m.m21(), 0);
    }

    public static ScreenRectangle scissor(GuiGraphics ctx) {
        return ctx.scissorStack.stack.peekLast();
    }

    public static ScreenRectangle maxBounds(ScreenRectangle r, Matrix3x2fc m) {
        float x0 = Float.MAX_VALUE, y0 = Float.MAX_VALUE, x1 = -Float.MAX_VALUE, y1 = -Float.MAX_VALUE;
        for (int i = 0; i < 4; i++) {
            float x = (i & 1) == 0 ? r.left() : r.right(), y = (i & 2) == 0 ? r.top() : r.bottom();
            float px = m.m00() * x + m.m10() * y + m.m20(), py = m.m01() * x + m.m11() * y + m.m21();
            x0 = Math.min(x0, px);
            y0 = Math.min(y0, py);
            x1 = Math.max(x1, px);
            y1 = Math.max(y1, py);
        }
        int left = (int) Math.floor(x0), top = (int) Math.floor(y0);
        return new ScreenRectangle(left, top, (int) Math.ceil(x1) - left, (int) Math.ceil(y1) - top);
    }

    /** Draws one shape after everything that was drawn before it. */
    public static void submit(GuiGraphics ctx, GuiElementRenderState state) {
        state.buildVertices(ctx.bufferSource.getBuffer(PipelineType.gui(state.pipeline(), state.textureSetup())));
    }

    /** What comes next lies over all that is there, also over items, which have depth. */
    public static void nextStratum(GuiGraphics ctx) {
        ctx.flush();
        RenderSystem.clear(256);
    }

    /** Items have depth here, so without this the count beside them would sink into them. */
    public static void item(GuiGraphics ctx, net.minecraft.world.item.ItemStack stack, int x, int y) {
        ctx.renderItem(stack, x, y);
        nextStratum(ctx);
    }

    public static void item(GuiGraphics ctx, net.minecraft.world.entity.LivingEntity holder, net.minecraft.world.item.ItemStack stack, int x, int y, int seed) {
        ctx.renderItem(holder, stack, x, y, seed);
        nextStratum(ctx);
    }

    public static void blur(GuiGraphics ctx) {
        ctx.flush();
        var mc = net.minecraft.client.Minecraft.getInstance();
        mc.gameRenderer.processBlurEffect();
        mc.getMainRenderTarget().bindWrite(false);
    }
}
