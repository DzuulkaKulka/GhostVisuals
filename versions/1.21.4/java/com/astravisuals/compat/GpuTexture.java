package com.astravisuals.compat;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.TextureUtil;
import org.lwjgl.opengl.GL30;

/** A texture on the graphics card, by its number. */
public class GpuTexture implements AutoCloseable {
    public static final int USAGE_COPY_DST = 1, USAGE_COPY_SRC = 2, USAGE_TEXTURE_BINDING = 4, USAGE_RENDER_ATTACHMENT = 8;

    final int id;
    private final int width, height;
    private final TextureFormat format;
    private final boolean owned;
    private int buffer;
    private boolean closed;

    GpuTexture(int id, int width, int height, TextureFormat format, boolean owned) {
        this.id = id;
        this.width = width;
        this.height = height;
        this.format = format;
        this.owned = owned;
    }

    public int getWidth(int level) {
        return width;
    }

    public int getHeight(int level) {
        return height;
    }

    public TextureFormat getFormat() {
        return format;
    }

    /** The frame buffer that draws into this texture alone. */
    int buffer() {
        // the game remakes its own textures on a resize, often under the same number, so those are attached anew each time
        if (buffer == 0 || !owned) {
            if (buffer == 0) buffer = GlStateManager.glGenFramebuffers();
            GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, buffer);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER,
                    format == TextureFormat.DEPTH32 ? GL30.GL_DEPTH_ATTACHMENT : GL30.GL_COLOR_ATTACHMENT0, GL30.GL_TEXTURE_2D, id, 0);
            if (format == TextureFormat.DEPTH32) {
                GL30.glDrawBuffer(GL30.GL_NONE);
                GL30.glReadBuffer(GL30.GL_NONE);
            }
        }
        return buffer;
    }

    public boolean isClosed() {
        return closed;
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        if (buffer != 0) GlStateManager._glDeleteFramebuffers(buffer);
        buffer = 0;
        if (owned) TextureUtil.releaseTextureId(id);
    }
}
