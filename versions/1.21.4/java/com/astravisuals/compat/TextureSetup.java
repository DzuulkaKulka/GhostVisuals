package com.astravisuals.compat;

public record TextureSetup(GpuTextureView view, GpuSampler sampler) {
    private static final TextureSetup NONE = new TextureSetup(null, null);

    public static TextureSetup singleTexture(GpuTextureView view, GpuSampler sampler) {
        return new TextureSetup(view, sampler);
    }

    public static TextureSetup noTexture() {
        return NONE;
    }
}
