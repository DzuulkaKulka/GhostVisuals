package com.ghostvisuals.client.gui;

import com.ghostvisuals.client.module.modules.visuals.ColorSaturation;
import com.ghostvisuals.client.module.modules.visuals.MotionBlur;
import com.ghostvisuals.client.module.modules.visuals.RainFx;
import com.ghostvisuals.client.module.modules.visuals.Sky;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.pipeline.BindGroupLayout;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.shaders.UniformType;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Optional;

/** Colour grading, tint and motion blur over the finished world, before menus and the HUD are drawn. */
public final class ScreenFx {

    private static final RenderPipeline PIPELINE = RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath("ghostvisuals", "pipeline/screen_fx"))
            .withVertexShader(Identifier.fromNamespaceAndPath("minecraft", "core/screenquad"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("ghostvisuals", "core/screen_fx"))
            .withBindGroupLayout(BindGroupLayout.builder().withSampler("InSampler").withSampler("PrevSampler")
                    .withUniform("FxConfig", UniformType.UNIFORM_BUFFER).build())
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
            .build();

    private static GpuTexture current;
    private static GpuTexture previous;
    private static GpuTextureView currentView;
    private static GpuTextureView previousView;
    private static GpuBuffer config;
    private static final ByteBuffer DATA = ByteBuffer.allocateDirect(144).order(ByteOrder.nativeOrder());
    private static long lastNanos;
    private static boolean history;
    private static java.lang.ref.WeakReference<Object> historyLevel = new java.lang.ref.WeakReference<>(null);
    private static int failures;
    private static long retryAt;

    private ScreenFx() {}

    public static void apply() {
        if (failures >= 3 || failures > 0 && System.nanoTime() - retryAt < 0) return;
        Minecraft mc = Minecraft.getInstance();
        ColorSaturation grade = ColorSaturation.active();
        MotionBlur blur = MotionBlur.active();
        float[] tint = Sky.tint();
        float[] rain = RainFx.lensDrops();
        if (mc.level == null || (grade == null && blur == null && tint == null && rain == null)) {
            history = false;
            return;
        }
        try {
            RenderTarget main = mc.gameRenderer.mainRenderTarget();
            GpuTexture source = main.getColorTexture();
            if (source == null) {
                history = false;
                return;
            }
            int w = source.getWidth(0), h = source.getHeight(0);
            if (w <= 0 || h <= 0) {
                history = false;
                return;
            }
            if (historyLevel.get() != mc.level) {
                history = false;
                historyLevel = new java.lang.ref.WeakReference<>(mc.level);
            }
            if (current == null || current.getFormat() != source.getFormat()
                    || current.getWidth(0) != w || current.getHeight(0) != h) resize(source, w, h);

            long now = System.nanoTime();
            float seconds = Math.min(0.1f, (now - lastNanos) / 1e9f);
            lastNanos = now;
            // the same trail length at every frame rate
            float weight = blur != null && history ? (float) Math.pow(blur.weight(), seconds * 60f) : 0f;

            DATA.clear();
            DATA.putFloat(grade == null ? 1f : grade.saturation()).putFloat(grade == null ? 1f : grade.contrast())
                    .putFloat(grade == null ? 1f : grade.brightness()).putFloat(grade == null ? 0f : grade.warmth());
            DATA.putFloat(weight).putFloat(grade == null ? 0f : grade.vibrance()).putFloat((float) w / h).putFloat(0f);
            for (int i = 0; i < 4; i++) DATA.putFloat(tint == null ? 0f : tint[i]);
            for (int i = 0; i < 24; i++) DATA.putFloat(rain == null ? 0f : rain[i]);
            DATA.flip();

            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            encoder.writeToBuffer(config.slice(), DATA);
            encoder.copyTextureToTexture(source, current, 0, 0, 0, 0, 0, w, h);
            var sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
            try (RenderPass pass = encoder.createRenderPass(() -> "ghostvisuals screen effects",
                    main.getColorTextureView(), Optional.empty())) {
                pass.setPipeline(PIPELINE);
                pass.bindTexture("InSampler", currentView, sampler);
                pass.bindTexture("PrevSampler", previousView, sampler);
                pass.setUniform("FxConfig", config);
                pass.draw(3, 1, 0, 0);
            }
            if (blur != null) encoder.copyTextureToTexture(source, previous, 0, 0, 0, 0, 0, w, h);
            history = blur != null;
            failures = 0;
        } catch (Throwable t) {
            releaseTextures();
            failures++;
            retryAt = System.nanoTime() + 5_000_000_000L;
            history = false;
            com.ghostvisuals.GhostMod.LOGGER.warn("Screen effects failed, attempt {} of 3", failures, t);
        }
    }

    private static void resize(GpuTexture source, int w, int h) {
        releaseTextures();
        int usage = GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING;
        current = RenderSystem.getDevice().createTexture("ghostvisuals fx current", usage, source.getFormat(), w, h, 1, 1);
        previous = RenderSystem.getDevice().createTexture("ghostvisuals fx previous", usage, source.getFormat(), w, h, 1, 1);
        currentView = RenderSystem.getDevice().createTextureView(current);
        previousView = RenderSystem.getDevice().createTextureView(previous);
        if (config == null) {
            config = RenderSystem.getDevice().createBuffer(() -> "ghostvisuals fx config",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, 144L);
        }
        history = false;
    }

    private static void releaseTextures() {
        close(currentView);
        close(previousView);
        close(current);
        close(previous);
        currentView = previousView = null;
        current = previous = null;
    }

    private static void close(AutoCloseable resource) {
        if (resource == null) return;
        try {
            resource.close();
        } catch (Exception e) {
            com.ghostvisuals.GhostMod.LOGGER.warn("Failed to close effect resource", e);
        }
    }
}
