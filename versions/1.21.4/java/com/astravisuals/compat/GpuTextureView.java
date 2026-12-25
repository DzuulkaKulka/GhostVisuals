package com.astravisuals.compat;

public record GpuTextureView(GpuTexture texture) implements AutoCloseable {
    public int getWidth(int level) {
        return texture.getWidth(level);
    }

    public int getHeight(int level) {
        return texture.getHeight(level);
    }

    @Override
    public void close() {}
}
