package com.astravisuals.compat;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL31;
import org.lwjgl.opengl.GL33;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A shader program with the state it draws in, as the newest game describes it. */
public final class RenderPipeline {
    /** Parts shared by several pipelines. */
    public record Snippet(List<BindGroupLayout> layouts) {}

    record Bound(int texture, GpuSampler sampler) {}

    private static final Pattern IMPORT = Pattern.compile("(?m)^\\s*#moj_import\\s*<([^:>]+):([^>]+)>.*$");

    private final ResourceLocation id, vertex, fragment;
    private final Map<String, String> defines;
    private final List<String> samplers, blocks;
    private final ColorTargetState color;
    private final DepthStencilState depth;
    private final boolean cull;
    final VertexFormat format;
    final VertexFormat.Mode mode;
    private int program;
    private boolean broken;

    RenderPipeline(ResourceLocation id, ResourceLocation vertex, ResourceLocation fragment, Map<String, String> defines, List<String> samplers,
                   List<String> blocks, ColorTargetState color, DepthStencilState depth, boolean cull, VertexFormat format, VertexFormat.Mode mode) {
        this.id = id;
        this.vertex = vertex;
        this.fragment = fragment;
        this.defines = defines;
        this.samplers = samplers;
        this.blocks = blocks;
        this.color = color;
        this.depth = depth;
        this.cull = cull;
        this.format = format;
        this.mode = mode;
    }

    public ResourceLocation getLocation() {
        return id;
    }

    /** Draws something of the game's with this pipeline. */
    public void run(Runnable draw) {
        begin(Map.of(), Map.of());
        draw.run();
        end();
    }

    /** The same with one smooth texture. */
    public void run(String sampler, int texture, Runnable draw) {
        begin(Map.of(sampler, new Bound(texture, Gpu.getSamplerCache().getClampToEdge(FilterMode.LINEAR))), Map.of());
        draw.run();
        end();
    }

    /** Turns the program on, with its state, textures and blocks. */
    void begin(Map<String, Bound> textures, Map<String, GpuBuffer> buffers) {
        if (program == 0 && !broken) load();
        if (color.blendFunction().isPresent()) {
            BlendFunction b = color.blendFunction().get();
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(b.source(), b.dest(), b.sourceAlpha(), b.destAlpha());
        } else RenderSystem.disableBlend();
        boolean write = color.writeMask() != 0;
        RenderSystem.colorMask(write, write, write, write);
        if (depth == null) {
            RenderSystem.disableDepthTest();
            RenderSystem.depthMask(false);
        } else {
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(depth.depthTest().gl);
            RenderSystem.depthMask(depth.writeDepth());
        }
        if (cull) RenderSystem.enableCull();
        else RenderSystem.disableCull();
        GlStateManager._glUseProgram(program);
        int active = GlStateManager._getActiveTexture();
        for (int i = 0; i < samplers.size(); i++) {
            Bound bound = textures.get(samplers.get(i));
            if (bound == null) continue;
            GlStateManager._activeTexture(GL33.GL_TEXTURE0 + i);
            GlStateManager._bindTexture(bound.texture);
            GL33.glBindSampler(i, bound.sampler == null ? 0 : bound.sampler.id);
        }
        GlStateManager._activeTexture(active);
        for (int i = 0; i < blocks.size(); i++) {
            GpuBuffer buffer = buffers.get(blocks.get(i));
            if (buffer == null) buffer = Blocks.of(blocks.get(i));
            if (buffer != null) GL31.glBindBufferBase(GL31.GL_UNIFORM_BUFFER, i, buffer.id);
        }
    }

    /** Back to what the game expects between its own draws. */
    void end() {
        for (int i = 0; i < samplers.size(); i++) GL33.glBindSampler(i, 0);
        GlStateManager._glUseProgram(0);
        RenderSystem.disableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.disableDepthTest();
        RenderSystem.depthFunc(515);
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
    }

    private void load() {
        broken = true;
        int vsh = compile(GL33.GL_VERTEX_SHADER, vertex, ".vsh"), fsh = compile(GL33.GL_FRAGMENT_SHADER, fragment, ".fsh");
        int made = GlStateManager.glCreateProgram();
        GlStateManager.glAttachShader(made, vsh);
        GlStateManager.glAttachShader(made, fsh);
        if (format != null) format.bindAttributes(made);
        GlStateManager.glLinkProgram(made);
        GlStateManager.glDeleteShader(vsh);
        GlStateManager.glDeleteShader(fsh);
        if (GL33.glGetProgrami(made, GL33.GL_LINK_STATUS) == 0)
            throw new IllegalStateException("Shader " + id + " does not link: " + GL33.glGetProgramInfoLog(made));
        GlStateManager._glUseProgram(made);
        for (int i = 0; i < samplers.size(); i++) {
            int at = GL33.glGetUniformLocation(made, samplers.get(i));
            if (at >= 0) GL33.glUniform1i(at, i);
        }
        for (int i = 0; i < blocks.size(); i++) {
            int at = GL31.glGetUniformBlockIndex(made, blocks.get(i));
            if (at != GL31.GL_INVALID_INDEX) GL31.glUniformBlockBinding(made, at, i);
        }
        program = made;
        broken = false;
    }

    private int compile(int type, ResourceLocation from, String end) {
        String path = from.getNamespace().equals("minecraft")
                ? "/assets/astravisuals/glsl/older/" + from.getPath().replace("core/", "") + end
                : "/assets/" + from.getNamespace() + "/glsl/" + from.getPath() + end;
        StringBuilder top = new StringBuilder("#version 150\n#extension GL_ARB_explicit_attrib_location : enable\n"
                + "#extension GL_ARB_shader_bit_encoding : enable\n");
        defines.forEach((name, value) -> top.append("#define ").append(name).append(' ').append(value).append('\n'));
        String text = top + imports(read(path)).replaceAll("(?m)^\\s*#version.*$", "")
                .replaceAll("layout\\s*\\(\\s*location\\s*=\\s*0\\s*\\)\\s*out", "out");
        int shader = GlStateManager.glCreateShader(type);
        GlStateManager.glShaderSource(shader, text);
        GlStateManager.glCompileShader(shader);
        if (GlStateManager.glGetShaderi(shader, GL33.GL_COMPILE_STATUS) == 0)
            throw new IllegalStateException("Shader " + path + " does not compile: " + GL33.glGetShaderInfoLog(shader));
        return shader;
    }

    private static String imports(String text) {
        Matcher m = IMPORT.matcher(text);
        return m.replaceAll(r -> Matcher.quoteReplacement(imports(read(r.group(1).equals("minecraft")
                ? "/assets/astravisuals/glsl/older/" + r.group(2)
                : "/assets/" + r.group(1) + "/glsl/include/" + r.group(2)))));
    }

    private static String read(String path) {
        try (InputStream in = RenderPipeline.class.getResourceAsStream(path)) {
            if (in == null) throw new IllegalStateException("No shader " + path);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException(path, e);
        }
    }
}
