package com.astravisuals.compat;

import org.lwjgl.opengl.GL31;

import java.nio.ByteBuffer;

/** A block of numbers for a shader. */
public final class GpuBuffer implements AutoCloseable {
    public static final int USAGE_COPY_DST = 1, USAGE_UNIFORM = 2, USAGE_MAP_WRITE = 4;

    final int id;

    GpuBuffer(long size) {
        id = GL31.glGenBuffers();
        GL31.glBindBuffer(GL31.GL_UNIFORM_BUFFER, id);
        GL31.glBufferData(GL31.GL_UNIFORM_BUFFER, size, GL31.GL_DYNAMIC_DRAW);
        GL31.glBindBuffer(GL31.GL_UNIFORM_BUFFER, 0);
    }

    void write(ByteBuffer data) {
        GL31.glBindBuffer(GL31.GL_UNIFORM_BUFFER, id);
        GL31.glBufferData(GL31.GL_UNIFORM_BUFFER, data, GL31.GL_DYNAMIC_DRAW);
        GL31.glBindBuffer(GL31.GL_UNIFORM_BUFFER, 0);
    }

    public GpuBuffer slice() {
        return this;
    }

    @Override
    public void close() {
        GL31.glDeleteBuffers(id);
    }
}
