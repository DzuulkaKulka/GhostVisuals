package com.astravisuals.compat;

import com.mojang.blaze3d.platform.GlStateManager;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;
import java.util.OptionalInt;
import java.util.function.Supplier;

public final class CommandEncoder {
    CommandEncoder() {}

    public void writeToBuffer(GpuBuffer buffer, ByteBuffer data) {
        buffer.write(Gpu.check(data));
    }

    public void copyTextureToTexture(GpuTexture from, GpuTexture to, int level, int toX, int toY, int fromX, int fromY, int w, int h) {
        int read = GL30.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING), draw = GL30.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int source = from.buffer(), dest = to.buffer();
        boolean cut = GL30.glIsEnabled(GL30.GL_SCISSOR_TEST);
        if (cut) GL30.glDisable(GL30.GL_SCISSOR_TEST);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, source);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, dest);
        GlStateManager._glBlitFrameBuffer(fromX, fromY, fromX + w, fromY + h, toX, toY, toX + w, toY + h,
                from.getFormat() == TextureFormat.DEPTH32 ? GL30.GL_DEPTH_BUFFER_BIT : GL30.GL_COLOR_BUFFER_BIT, GL30.GL_NEAREST);
        if (cut) GL30.glEnable(GL30.GL_SCISSOR_TEST);
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, read);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, draw);
    }

    /** Clears both, whatever the caller draws into now. */
    public void clearColorAndDepthTextures(GpuTexture color, int argb, GpuTexture depth, double far) {
        int before = GlStateManager.getBoundFramebuffer();
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, color.buffer());
        GlStateManager._colorMask(true, true, true, true);
        GL30.glClearColor((argb >> 16 & 255) / 255f, (argb >> 8 & 255) / 255f, (argb & 255) / 255f, (argb >>> 24) / 255f);
        GL30.glClear(GL30.GL_COLOR_BUFFER_BIT);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, depth.buffer());
        GlStateManager._depthMask(true);
        GL30.glClearDepth(far);
        GL30.glClear(GL30.GL_DEPTH_BUFFER_BIT);
        GL30.glClearDepth(1);
        GL30.glClearColor(0, 0, 0, 0);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, before);
    }

    public RenderPass createRenderPass(Supplier<String> name, GpuTextureView into, OptionalInt clear) {
        return new RenderPass(into.texture(), clear);
    }
}
