package com.astravisuals.compat;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.MeshData;
import net.minecraft.client.renderer.RenderType;
import org.lwjgl.opengl.GL30;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/** A render type of this game that draws with one of our pipelines. */
public final class PipelineType extends RenderType {
    private record Gui(RenderPipeline pipeline, TextureSetup textures) {}

    private static final Map<Gui, PipelineType> GUI = new HashMap<>();

    private final RenderPipeline pipeline;
    private final Supplier<Map<String, RenderPipeline.Bound>> textures;
    private final OutputTarget output;

    private PipelineType(String name, RenderPipeline pipeline, OutputTarget output, Supplier<Map<String, RenderPipeline.Bound>> textures) {
        super(name, pipeline.format, pipeline.mode, 4096, false, false, () -> {}, () -> {});
        this.pipeline = pipeline;
        this.textures = textures;
        this.output = output;
    }

    public static RenderType create(String name, RenderSetup setup) {
        return new PipelineType(name, setup.pipeline, setup.output, () -> {
            Map<String, RenderPipeline.Bound> bound = new HashMap<>();
            setup.textures.forEach((key, texture) -> bound.put(key, texture.bound()));
            return bound;
        });
    }

    public static boolean outputs(RenderType type, OutputTarget output) {
        return type instanceof PipelineType own && own.output == output;
    }

    /** The texture a type of the game draws with; null when it has none, or for things that are not models. */
    public static net.minecraft.resources.ResourceLocation texture(RenderType type) {
        if (!(type instanceof CompositeRenderType game) || type.format() != com.mojang.blaze3d.vertex.DefaultVertexFormat.NEW_ENTITY
                || type.mode() != com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS) return null;
        var texture = game.state.textureState.cutoutTexture().orElse(null);
        return net.minecraft.client.renderer.texture.TextureAtlas.LOCATION_BLOCKS.equals(texture) ? null : texture;
    }

    static PipelineType gui(RenderPipeline pipeline, TextureSetup setup) {
        return GUI.computeIfAbsent(new Gui(pipeline, setup), key -> {
            Map<String, RenderPipeline.Bound> bound = setup.view() == null ? Map.of()
                    : Map.of("Sampler0", new RenderPipeline.Bound(setup.view().texture().id, setup.sampler()));
            return new PipelineType("ghostvisuals_gui", pipeline, null, () -> bound);
        });
    }

    @Override
    public void draw(MeshData mesh) {
        RenderTarget target = output == null ? null : output.target().get();
        int before = target == null ? 0 : GlStateManager.getBoundFramebuffer();
        if (target != null) GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, target.frameBufferId);
        pipeline.begin(textures.get(), Map.of());
        BufferUploader.draw(mesh);
        pipeline.end();
        if (target != null) GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, before);
    }

}
