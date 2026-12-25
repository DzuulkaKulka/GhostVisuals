package com.astravisuals.compat;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.resources.Identifier;

/** Builds a pipeline of this game from a description written for the newest one. */
public final class Pipelines {
    private Pipelines() {}

    public static Builder builder(RenderPipeline.Snippet... snippets) {
        return new Builder(RenderPipeline.builder(snippets));
    }

    public static final class Builder {
        private final RenderPipeline.Builder to;
        private VertexFormat format;
        private PrimitiveTopology topology;
        private boolean depth;

        private Builder(RenderPipeline.Builder to) {
            this.to = to;
        }

        public Builder withLocation(Identifier id) {
            to.withLocation(id);
            return this;
        }

        public Builder withVertexShader(Identifier id) {
            to.withVertexShader(id);
            return this;
        }

        public Builder withFragmentShader(Identifier id) {
            to.withFragmentShader(id);
            return this;
        }

        public Builder withVertexShader(String id) {
            to.withVertexShader(id);
            return this;
        }

        public Builder withFragmentShader(String id) {
            to.withFragmentShader(id);
            return this;
        }

        public Builder withShaderDefine(String name) {
            to.withShaderDefine(name);
            return this;
        }

        public Builder withShaderDefine(String name, int value) {
            to.withShaderDefine(name, value);
            return this;
        }

        public Builder withShaderDefine(String name, float value) {
            to.withShaderDefine(name, value);
            return this;
        }

        public Builder withBindGroupLayout(BindGroupLayout layout) {
            layout.samplers().forEach(to::withSampler);
            layout.uniforms().forEach(u -> to.withUniform(u.getKey(), u.getValue()));
            return this;
        }

        public Builder withColorTargetState(ColorTargetState state) {
            if (state.blendFunction().isPresent()) to.withBlend(state.blendFunction().get());
            else to.withoutBlend();
            to.withColorWrite(state.writeMask() != 0);
            return this;
        }

        public Builder withDepthStencilState(DepthStencilState state) {
            depth = true;
            to.withDepthTestFunction(state.depthTest().old).withDepthWrite(state.writeDepth());
            return this;
        }

        public Builder withVertexBinding(int slot, VertexFormat format) {
            this.format = format;
            return this;
        }

        public Builder withPrimitiveTopology(PrimitiveTopology topology) {
            this.topology = topology;
            return this;
        }

        public Builder withCull(boolean cull) {
            to.withCull(cull);
            return this;
        }

        public RenderPipeline build() {
            if (topology != null)
                to.withVertexFormat(format == null ? com.mojang.blaze3d.vertex.DefaultVertexFormat.EMPTY : format, topology.mode);
            // there, a pipeline without a depth state does not touch depth
            if (!depth) to.withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST).withDepthWrite(false);
            return to.build();
        }
    }
}
