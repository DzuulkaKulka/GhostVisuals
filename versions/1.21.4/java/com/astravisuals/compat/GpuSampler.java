package com.astravisuals.compat;

import org.lwjgl.opengl.GL33;

/** How a texture is read, kept apart from the texture so that the game's own settings stay. */
public final class GpuSampler {
    private static GpuSampler nearest, linear;

    final int id;

    private GpuSampler(int filter) {
        id = GL33.glGenSamplers();
        GL33.glSamplerParameteri(id, GL33.GL_TEXTURE_MIN_FILTER, filter);
        GL33.glSamplerParameteri(id, GL33.GL_TEXTURE_MAG_FILTER, filter);
        GL33.glSamplerParameteri(id, GL33.GL_TEXTURE_WRAP_S, GL33.GL_CLAMP_TO_EDGE);
        GL33.glSamplerParameteri(id, GL33.GL_TEXTURE_WRAP_T, GL33.GL_CLAMP_TO_EDGE);
    }

    static GpuSampler of(FilterMode mode) {
        if (mode == FilterMode.LINEAR) return linear == null ? linear = new GpuSampler(GL33.GL_LINEAR) : linear;
        return nearest == null ? nearest = new GpuSampler(GL33.GL_NEAREST) : nearest;
    }

    public static final class Cache {
        public GpuSampler getClampToEdge(FilterMode mode) {
            return of(mode);
        }
    }
}
