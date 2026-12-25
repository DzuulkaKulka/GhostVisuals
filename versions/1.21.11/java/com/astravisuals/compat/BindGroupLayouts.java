package com.astravisuals.compat;

import com.mojang.blaze3d.shaders.UniformType;

public final class BindGroupLayouts {
    private BindGroupLayouts() {}

    public static final BindGroupLayout MATRICES_PROJECTION = BindGroupLayout.builder()
            .withUniform("DynamicTransforms", UniformType.UNIFORM_BUFFER)
            .withUniform("Projection", UniformType.UNIFORM_BUFFER).build();
    public static final BindGroupLayout FOG = BindGroupLayout.builder().withUniform("Fog", UniformType.UNIFORM_BUFFER).build();
    public static final BindGroupLayout GLOBALS = BindGroupLayout.builder().withUniform("Globals", UniformType.UNIFORM_BUFFER).build();
    public static final BindGroupLayout SAMPLER0 = BindGroupLayout.builder().withSampler("Sampler0").build();
    public static final BindGroupLayout SAMPLER2 = BindGroupLayout.builder().withSampler("Sampler2").build();
    public static final BindGroupLayout SAMPLER0_SAMPLER2 = BindGroupLayout.builder().withSampler("Sampler0").withSampler("Sampler2").build();
}
