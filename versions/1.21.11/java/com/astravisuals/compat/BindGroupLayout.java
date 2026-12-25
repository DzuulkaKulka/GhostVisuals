package com.astravisuals.compat;

import com.mojang.blaze3d.shaders.UniformType;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Names of samplers and uniform blocks; the newest game keeps them in a class like this. */
public record BindGroupLayout(List<String> samplers, List<Map.Entry<String, UniformType>> uniforms) {
    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private final List<String> samplers = new ArrayList<>();
        private final List<Map.Entry<String, UniformType>> uniforms = new ArrayList<>();

        public Builder withSampler(String name) {
            samplers.add(name);
            return this;
        }

        public Builder withUniform(String name, UniformType type) {
            uniforms.add(Map.entry(name, type));
            return this;
        }

        public BindGroupLayout build() {
            return new BindGroupLayout(List.copyOf(samplers), List.copyOf(uniforms));
        }
    }
}
