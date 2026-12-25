package com.astravisuals.compat;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.TextureUtil;
import org.lwjgl.opengl.GL30;

import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;

/** The graphics device of the newest game, on top of plain OpenGL. */
public final class Gpu {
    private static final Gpu DEVICE = new Gpu();
    private static final GpuSampler.Cache SAMPLERS = new GpuSampler.Cache();
    private static final CommandEncoder ENCODER = new CommandEncoder();
    private static final Map<RenderTarget, GpuTextureView[]> TARGETS = new WeakHashMap<>();
    private static final Map<Integer, GpuTextureView> VIEWS = new HashMap<>();

    private Gpu() {}

    public static Gpu getDevice() {
        return DEVICE;
    }

    public static GpuSampler.Cache getSamplerCache() {
        return SAMPLERS;
    }

    public CommandEncoder createCommandEncoder() {
        return ENCODER;
    }

    public GpuBuffer createBuffer(Supplier<String> name, int usage, long size) {
        return new GpuBuffer(size);
    }

    public GpuTextureView createTextureView(GpuTexture texture) {
        return new GpuTextureView(texture);
    }

    public GpuTexture createTexture(Supplier<String> name, int usage, TextureFormat format, int width, int height, int depth, int levels) {
        return createTexture(name.get(), usage, format, width, height, depth, levels);
    }

    public GpuTexture createTexture(String name, int usage, TextureFormat format, int width, int height, int depth, int levels) {
        int id = TextureUtil.generateTextureId();
        GlStateManager._bindTexture(id);
        boolean deep = format == TextureFormat.DEPTH32;
        GL30.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_MIN_FILTER, GL30.GL_NEAREST);
        GL30.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_MAG_FILTER, GL30.GL_NEAREST);
        GL30.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_WRAP_S, GL30.GL_CLAMP_TO_EDGE);
        GL30.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_WRAP_T, GL30.GL_CLAMP_TO_EDGE);
        GL30.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_MAX_LEVEL, 0);
        if (deep) GL30.glTexParameteri(GL30.GL_TEXTURE_2D, GL30.GL_TEXTURE_COMPARE_MODE, 0);
        GlStateManager._texImage2D(GL30.GL_TEXTURE_2D, 0, deep ? GL30.GL_DEPTH_COMPONENT : GL30.GL_RGBA8, width, height, 0,
                deep ? GL30.GL_DEPTH_COMPONENT : GL30.GL_RGBA, deep ? GL30.GL_FLOAT : GL30.GL_UNSIGNED_BYTE, null);
        GlStateManager._bindTexture(0);
        return new GpuTexture(id, width, height, format, true);
    }

    private static GpuTextureView of(RenderTarget target, int which) {
        int id = which == 0 ? target.getColorTextureId() : target.getDepthTextureId();
        if (id <= 0) return null;
        GpuTextureView[] views = TARGETS.computeIfAbsent(target, key -> new GpuTextureView[2]);
        GpuTextureView old = views[which];
        // the size of the target can change under the same number
        if (old != null && old.texture().id == id && old.getWidth(0) == target.width && old.getHeight(0) == target.height) return old;
        if (old != null) old.texture().close();
        return views[which] = new GpuTextureView(new GpuTexture(id, target.width, target.height,
                which == 0 ? TextureFormat.RGBA8 : TextureFormat.DEPTH32, false));
    }

    public static GpuTextureView colorView(RenderTarget target) {
        return of(target, 0);
    }

    public static GpuTextureView depthView(RenderTarget target) {
        return of(target, 1);
    }

    public static GpuTexture color(RenderTarget target) {
        GpuTextureView view = of(target, 0);
        return view == null ? null : view.texture();
    }

    public static GpuTexture depth(RenderTarget target) {
        GpuTextureView view = of(target, 1);
        return view == null ? null : view.texture();
    }

    /** A texture of the game by its number, only to be read. */
    public static GpuTextureView view(int id) {
        return VIEWS.computeIfAbsent(id, key -> new GpuTextureView(new GpuTexture(key, 0, 0, TextureFormat.RGBA8, false)));
    }

    static ByteBuffer check(ByteBuffer data) {
        if (!data.isDirect()) throw new IllegalArgumentException("direct buffer needed");
        return data;
    }
}
