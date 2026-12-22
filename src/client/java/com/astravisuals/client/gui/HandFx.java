package com.astravisuals.client.gui;

import com.astravisuals.client.module.modules.visuals.HandChams;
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
import net.minecraft.util.Mth;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Optional;

/**
 * Hand Chams. Runs right after the hand is drawn: the game clears depth before that pass,
 * so every pixel with depth belongs to a hand or a held item.
 */
public final class HandFx {

    private static final RenderPipeline AURA = pipeline("hand_aura", BindGroupLayout.builder()
            .withSampler("DepthSampler").withSampler("PrevSampler")
            .withUniform("ChamsConfig", UniformType.UNIFORM_BUFFER).build());
    private static final RenderPipeline PAINT = pipeline("hand_chams", BindGroupLayout.builder()
            .withSampler("InSampler").withSampler("DepthSampler").withSampler("AuraSampler")
            .withUniform("ChamsConfig", UniformType.UNIFORM_BUFFER).build());

    private static GpuTexture copy;
    private static GpuTextureView copyView;
    private static final GpuTexture[] aura = new GpuTexture[2];
    private static final GpuTextureView[] auraView = new GpuTextureView[2];
    private static GpuBuffer config;
    private static final ByteBuffer DATA = ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder());
    private static int frame;
    private static long lastNanos;
    private static float lastYaw, lastPitch, clock;
    private static boolean history;
    private static boolean failed;

    private HandFx() {}

    private static RenderPipeline pipeline(String shader, BindGroupLayout layout) {
        return RenderPipeline.builder()
                .withLocation(Identifier.fromNamespaceAndPath("astravisuals", "pipeline/" + shader))
                .withVertexShader(Identifier.fromNamespaceAndPath("minecraft", "core/screenquad"))
                .withFragmentShader(Identifier.fromNamespaceAndPath("astravisuals", "core/" + shader))
                .withBindGroupLayout(layout)
                .withColorTargetState(ColorTargetState.DEFAULT)
                .withPrimitiveTopology(PrimitiveTopology.TRIANGLES)
                .build();
    }

    public static void apply() {
        if (failed) return;
        Minecraft mc = Minecraft.getInstance();
        HandChams chams = HandChams.active();
        if (chams == null || mc.level == null || mc.player == null || !mc.options.getCameraType().isFirstPerson()) {
            history = false;
            return;
        }
        try {
            RenderTarget main = mc.gameRenderer.mainRenderTarget();
            GpuTexture source = main.getColorTexture();
            if (source == null || main.getDepthTextureView() == null) return;
            int w = source.getWidth(0), h = source.getHeight(0);
            if (copy == null || copy.getWidth(0) != w || copy.getHeight(0) != h) resize(source, w, h);

            long now = System.nanoTime();
            float seconds = Math.min(0.1f, (now - lastNanos) / 1e9f);
            lastNanos = now;
            clock = (clock + seconds) % 600f;

            // the trail stays behind in the world while the view turns
            float yaw = mc.player.getViewYRot(1f), pitch = mc.player.getViewXRot(1f);
            float vertical = Math.max(30f, mc.options.fov().get());
            float shiftX = history ? -Mth.wrapDegrees(yaw - lastYaw) / (vertical * w / h) : 0f;
            float shiftY = history ? (pitch - lastPitch) / vertical : 0f;
            lastYaw = yaw;
            lastPitch = pitch;

            float trail = chams.trail();
            int glow = chams.glow();
            DATA.clear();
            DATA.putFloat(clock).putFloat(chams.style()).putFloat(chams.fill()).putFloat(chams.size());
            DATA.putFloat((glow >> 16 & 255) / 255f).putFloat((glow >> 8 & 255) / 255f).putFloat((glow & 255) / 255f)
                    .putFloat(trail);
            DATA.putFloat(shiftX).putFloat(shiftY)
                    .putFloat((float) Math.pow(0.86f + 0.11f * trail, seconds * 60f)).putFloat(0.34f * seconds);
            DATA.putFloat((float) w / h).putFloat(history ? 1f : 0f).putFloat(chams.outline() ? 1f : 0f).putFloat(0f);
            DATA.flip();

            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            encoder.writeToBuffer(config.slice(), DATA);
            encoder.copyTextureToTexture(source, copy, 0, 0, 0, 0, 0, w, h);
            var nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
            var linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
            int next = frame ^ 1;
            try (RenderPass pass = encoder.createRenderPass(() -> "ghostvisuals hand trail",
                    auraView[next], Optional.empty())) {
                pass.setPipeline(AURA);
                pass.bindTexture("DepthSampler", main.getDepthTextureView(), nearest);
                pass.bindTexture("PrevSampler", auraView[frame], linear);
                pass.setUniform("ChamsConfig", config);
                pass.draw(3, 1, 0, 0);
            }
            frame = next;
            try (RenderPass pass = encoder.createRenderPass(() -> "ghostvisuals hand chams",
                    main.getColorTextureView(), Optional.empty())) {
                pass.setPipeline(PAINT);
                pass.bindTexture("InSampler", copyView, nearest);
                pass.bindTexture("DepthSampler", main.getDepthTextureView(), nearest);
                pass.bindTexture("AuraSampler", auraView[frame], linear);
                pass.setUniform("ChamsConfig", config);
                pass.draw(3, 1, 0, 0);
            }
            history = true;
        } catch (Throwable t) {
            failed = true;
            com.astravisuals.AstraMod.LOGGER.warn("Hand Chams failed and is off until restart", t);
        }
    }

    private static void resize(GpuTexture source, int w, int h) {
        if (copy != null) {
            copyView.close();
            copy.close();
            for (int i = 0; i < 2; i++) {
                auraView[i].close();
                aura[i].close();
            }
        }
        var device = RenderSystem.getDevice();
        copy = device.createTexture("ghostvisuals hand copy",
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, source.getFormat(), w, h, 1, 1);
        copyView = device.createTextureView(copy);
        for (int i = 0; i < 2; i++) {
            aura[i] = device.createTexture("ghostvisuals hand trail " + i,
                    GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING, source.getFormat(),
                    Math.max(1, w / 3), Math.max(1, h / 3), 1, 1);
            auraView[i] = device.createTextureView(aura[i]);
        }
        if (config == null) {
            config = device.createBuffer(() -> "ghostvisuals hand config",
                    GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, 64L);
        }
        history = false;
    }
}
