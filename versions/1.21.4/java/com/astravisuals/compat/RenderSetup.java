package com.astravisuals.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

/** What a render type draws with. */
public final class RenderSetup {
    record Texture(ResourceLocation id, Supplier<GpuSampler> sampler) {
        RenderPipeline.Bound bound() {
            return new RenderPipeline.Bound(Minecraft.getInstance().getTextureManager().getTexture(id).getId(), sampler == null ? null : sampler.get());
        }
    }

    final RenderPipeline pipeline;
    final Map<String, Texture> textures;
    final OutputTarget output;

    private RenderSetup(RenderPipeline pipeline, Map<String, Texture> textures, OutputTarget output) {
        this.pipeline = pipeline;
        this.textures = textures;
        this.output = output;
    }

    public static Builder builder(RenderPipeline pipeline) {
        return new Builder(pipeline);
    }

    public static final class Builder {
        private final RenderPipeline pipeline;
        private final Map<String, Texture> textures = new LinkedHashMap<>();
        private OutputTarget output;

        private Builder(RenderPipeline pipeline) {
            this.pipeline = pipeline;
        }

        public Builder withTexture(String name, ResourceLocation id) {
            // the game sets how its own textures are read
            return withTexture(name, id, () -> GpuSampler.of(FilterMode.NEAREST));
        }

        public Builder withTexture(String name, ResourceLocation id, Supplier<GpuSampler> sampler) {
            textures.put(name, new Texture(id, sampler));
            return this;
        }

        public Builder setOutputTarget(OutputTarget output) {
            this.output = output;
            return this;
        }

        public RenderSetup createRenderSetup() {
            return new RenderSetup(pipeline, Map.copyOf(textures), output);
        }
    }
}
