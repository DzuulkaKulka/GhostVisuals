package com.astravisuals.compat;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.BufferUploader;
import org.lwjgl.opengl.GL30;

import java.util.HashMap;
import java.util.Map;
import java.util.OptionalInt;

/** One draw over a whole texture. */
public final class RenderPass implements AutoCloseable {
    private static int empty;

    private final int before, x, y, w, h;
    private final boolean cut;
    private final Map<String, RenderPipeline.Bound> textures = new HashMap<>();
    private final Map<String, GpuBuffer> buffers = new HashMap<>();
    private RenderPipeline pipeline;

    RenderPass(GpuTexture into, OptionalInt clear) {
        before = GlStateManager.getBoundFramebuffer();
        x = GlStateManager.Viewport.x();
        y = GlStateManager.Viewport.y();
        w = GlStateManager.Viewport.width();
        h = GlStateManager.Viewport.height();
        cut = GL30.glIsEnabled(GL30.GL_SCISSOR_TEST);
        if (cut) GL30.glDisable(GL30.GL_SCISSOR_TEST);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, into.buffer());
        GlStateManager._viewport(0, 0, into.getWidth(0), into.getHeight(0));
        if (clear.isPresent()) {
            int argb = clear.getAsInt();
            GlStateManager._colorMask(true, true, true, true);
            GL30.glClearColor((argb >> 16 & 255) / 255f, (argb >> 8 & 255) / 255f, (argb & 255) / 255f, (argb >>> 24) / 255f);
            GL30.glClear(GL30.GL_COLOR_BUFFER_BIT);
        }
    }

    public void setPipeline(RenderPipeline pipeline) {
        this.pipeline = pipeline;
    }

    public void bindTexture(String name, GpuTextureView view, GpuSampler sampler) {
        textures.put(name, new RenderPipeline.Bound(view.texture().id, sampler));
    }

    public void setUniform(String name, GpuBuffer buffer) {
        buffers.put(name, buffer);
    }

    public void draw(int first, int count) {
        pipeline.begin(textures, buffers);
        // nothing of the game may stay bound: these draws have no vertices of their own
        BufferUploader.reset();
        if (empty == 0) empty = GlStateManager._glGenVertexArrays();
        GlStateManager._glBindVertexArray(empty);
        GL30.glDrawArrays(GL30.GL_TRIANGLES, first, count);
        GlStateManager._glBindVertexArray(0);
        pipeline.end();
    }

    @Override
    public void close() {
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, before);
        GlStateManager._viewport(x, y, w, h);
        if (cut) GL30.glEnable(GL30.GL_SCISSOR_TEST);
    }
}
