package com.astravisuals.compat;

import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Builds a pipeline for this game from a description written for the newest one. */
public final class Pipelines {
    private Pipelines() {}

    public static Builder builder(RenderPipeline.Snippet... snippets) {
        Builder builder = new Builder();
        for (RenderPipeline.Snippet snippet : snippets) snippet.layouts().forEach(builder::withBindGroupLayout);
        return builder;
    }

    public static final class Builder {
        private final Map<String, String> defines = new LinkedHashMap<>();
        private final List<String> samplers = new ArrayList<>(), blocks = new ArrayList<>();
        private ResourceLocation id, vertex, fragment;
        private ColorTargetState color = ColorTargetState.DEFAULT;
        private DepthStencilState depth;
        private boolean cull = true;
        private VertexFormat format;
        private VertexFormat.Mode mode = VertexFormat.Mode.TRIANGLES;

        public Builder withLocation(ResourceLocation id) {
            this.id = id;
            return this;
        }

        public Builder withVertexShader(ResourceLocation id) {
            vertex = id;
            return this;
        }

        public Builder withFragmentShader(ResourceLocation id) {
            fragment = id;
            return this;
        }

        public Builder withVertexShader(String id) {
            return withVertexShader(ResourceLocation.parse(id));
        }

        public Builder withFragmentShader(String id) {
            return withFragmentShader(ResourceLocation.parse(id));
        }

        public Builder withShaderDefine(String name) {
            defines.put(name, "");
            return this;
        }

        public Builder withShaderDefine(String name, int value) {
            defines.put(name, String.valueOf(value));
            return this;
        }

        public Builder withShaderDefine(String name, float value) {
            defines.put(name, String.valueOf(value));
            return this;
        }

        public Builder withBindGroupLayout(BindGroupLayout layout) {
            samplers.addAll(layout.samplers());
            layout.uniforms().forEach(u -> blocks.add(u.getKey()));
            return this;
        }

        public Builder withColorTargetState(ColorTargetState state) {
            color = state;
            return this;
        }

        public Builder withDepthStencilState(DepthStencilState state) {
            depth = state;
            return this;
        }

        public Builder withVertexBinding(int slot, VertexFormat format) {
            this.format = format;
            return this;
        }

        public Builder withPrimitiveTopology(PrimitiveTopology topology) {
            mode = topology.mode;
            return this;
        }

        public Builder withCull(boolean cull) {
            this.cull = cull;
            return this;
        }

        public RenderPipeline build() {
            return new RenderPipeline(id, vertex, fragment, Map.copyOf(defines), samplers.stream().distinct().toList(),
                    blocks.stream().distinct().toList(), color, depth, cull, format, mode);
        }
    }
}
