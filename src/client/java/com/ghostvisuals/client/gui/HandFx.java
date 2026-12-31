package com.ghostvisuals.client.gui;

import com.ghostvisuals.client.module.modules.visuals.Chams;
import com.ghostvisuals.client.module.modules.visuals.HandChams;
import com.ghostvisuals.client.module.modules.visuals.PlayerChams;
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
 * Paints chams and their trail. Hands: right after the hand pass, whose depth holds only hands and items.
 * Players: right after the world, using the depth that {@link PlayerMarks} collected for them.
 */
public final class HandFx {

    private static final HandFx HANDS = new HandFx(false);
    private static final HandFx PLAYERS = new HandFx(true);

    private final boolean players;
    private final RenderPipeline tilePipeline, auraPipeline, paintPipeline;
    private GpuTexture copy, tiles;
    private GpuTextureView copyView, tilesView;
    private final GpuTexture[] aura = new GpuTexture[2];
    private final GpuTextureView[] auraView = new GpuTextureView[2];
    private GpuBuffer config;
    private final ByteBuffer data = ByteBuffer.allocateDirect(64).order(ByteOrder.nativeOrder());
    private int frame;
    private long lastNanos;
    private float lastYaw, lastPitch, clock;
    private boolean history;
    private java.lang.ref.WeakReference<Object> historyLevel = new java.lang.ref.WeakReference<>(null);
    private int failures;
    private long retryAt;

    private HandFx(boolean players) {
        this.players = players;
        BindGroupLayout.Builder tileLayout = BindGroupLayout.builder()
                .withSampler("DepthSampler")
                .withUniform("ChamsConfig", UniformType.UNIFORM_BUFFER);
        BindGroupLayout.Builder auraLayout = BindGroupLayout.builder()
                .withSampler("DepthSampler").withSampler("PrevSampler").withSampler("TileSampler")
                .withUniform("ChamsConfig", UniformType.UNIFORM_BUFFER);
        BindGroupLayout.Builder paintLayout = BindGroupLayout.builder()
                .withSampler("InSampler").withSampler("DepthSampler").withSampler("AuraSampler")
                .withUniform("ChamsConfig", UniformType.UNIFORM_BUFFER);
        if (players) {
            tileLayout.withSampler("SceneSampler");
            auraLayout.withSampler("SceneSampler");
            paintLayout.withSampler("SceneSampler");
        }
        tilePipeline = pipeline("hand_tiles", tileLayout.build());
        auraPipeline = pipeline("hand_aura", auraLayout.build());
        paintPipeline = pipeline("hand_chams", paintLayout.build());
    }

    private RenderPipeline pipeline(String shader, BindGroupLayout layout) {
        RenderPipeline.Builder builder = RenderPipeline.builder()
                .withLocation(Identifier.fromNamespaceAndPath("ghostvisuals",
                        "pipeline/" + shader + (players ? "_players" : "")))
                .withVertexShader(Identifier.fromNamespaceAndPath("minecraft", "core/screenquad"))
                .withFragmentShader(Identifier.fromNamespaceAndPath("ghostvisuals", "core/" + shader))
                .withBindGroupLayout(layout)
                .withColorTargetState(ColorTargetState.DEFAULT)
                .withPrimitiveTopology(PrimitiveTopology.TRIANGLES);
        if (players) builder.withShaderDefine("PLAYERS");
        return builder.build();
    }

    /** Whether the hand needs a pass of its own this frame. */
    public static boolean wanted() {
        return HandChams.active() != null && Minecraft.getInstance().options.getCameraType().isFirstPerson();
    }

    public static void apply() {
        Minecraft mc = Minecraft.getInstance();
        Chams chams = HandChams.active();
        if (chams == null || !mc.options.getCameraType().isFirstPerson()) {
            HANDS.history = false;
            return;
        }
        HANDS.draw(chams, null);
    }

    public static void applyPlayers() {
        Chams chams = PlayerChams.active();
        RenderTarget marks = PlayerMarks.finish();
        if (chams == null || marks == null) {
            PLAYERS.history = false;
            return;
        }
        PLAYERS.draw(chams, marks);
    }

    private void draw(Chams chams, RenderTarget marks) {
        Minecraft mc = Minecraft.getInstance();
        if (failures >= 3 || failures > 0 && System.nanoTime() - retryAt < 0 || mc.level == null || mc.player == null) {
            history = false;
            return;
        }
        try {
            RenderTarget main = mc.gameRenderer.mainRenderTarget();
            GpuTexture source = main.getColorTexture();
            if (source == null || main.getDepthTextureView() == null || (players && marks.getDepthTextureView() == null)) {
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
            if (copy == null || copy.getFormat() != source.getFormat()
                    || copy.getWidth(0) != w || copy.getHeight(0) != h) resize(source, w, h);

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
            data.clear();
            data.putFloat(clock).putFloat(chams.style()).putFloat(chams.fill()).putFloat(chams.size());
            data.putFloat((glow >> 16 & 255) / 255f).putFloat((glow >> 8 & 255) / 255f).putFloat((glow & 255) / 255f)
                    .putFloat(trail);
            data.putFloat(shiftX).putFloat(shiftY)
                    .putFloat((float) Math.pow(0.86f + 0.11f * trail, seconds * 60f)).putFloat(0.34f * seconds);
            data.putFloat((float) w / h).putFloat(history ? 1f : 0f).putFloat(chams.outline() ? 1f : 0f).putFloat(0f);
            data.flip();

            CommandEncoder encoder = RenderSystem.getDevice().createCommandEncoder();
            encoder.writeToBuffer(config.slice(), data);
            encoder.copyTextureToTexture(source, copy, 0, 0, 0, 0, 0, w, h);
            var nearest = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
            GpuTextureView depth = players ? marks.getDepthTextureView() : main.getDepthTextureView();
            var linear = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
            int next = frame ^ 1;
            try (RenderPass pass = encoder.createRenderPass(() -> "ghostvisuals hand tiles",
                    tilesView, Optional.empty())) {
                pass.setPipeline(tilePipeline);
                pass.bindTexture("DepthSampler", depth, nearest);
                if (players) pass.bindTexture("SceneSampler", main.getDepthTextureView(), nearest);
                pass.setUniform("ChamsConfig", config);
                pass.draw(3, 1, 0, 0);
            }
            try (RenderPass pass = encoder.createRenderPass(() -> "ghostvisuals hand trail",
                    auraView[next], Optional.empty())) {
                pass.setPipeline(auraPipeline);
                pass.bindTexture("DepthSampler", depth, nearest);
                if (players) pass.bindTexture("SceneSampler", main.getDepthTextureView(), nearest);
                pass.bindTexture("PrevSampler", auraView[frame], linear);
                pass.bindTexture("TileSampler", tilesView, nearest);
                pass.setUniform("ChamsConfig", config);
                pass.draw(3, 1, 0, 0);
            }
            frame = next;
            try (RenderPass pass = encoder.createRenderPass(() -> "ghostvisuals hand chams",
                    main.getColorTextureView(), Optional.empty())) {
                pass.setPipeline(paintPipeline);
                pass.bindTexture("InSampler", copyView, nearest);
                pass.bindTexture("DepthSampler", depth, nearest);
                if (players) pass.bindTexture("SceneSampler", main.getDepthTextureView(), nearest);
                pass.bindTexture("AuraSampler", auraView[frame], linear);
                pass.setUniform("ChamsConfig", config);
                pass.draw(3, 1, 0, 0);
            }
            history = true;
            failures = 0;
        } catch (Throwable t) {
            releaseTextures();
            failures++;
            retryAt = System.nanoTime() + 5_000_000_000L;
            history = false;
            com.ghostvisuals.GhostMod.LOGGER.warn((players ? "Player" : "Hand") + " Chams failed, attempt " + failures + " of 3", t);
        }
    }

    private void resize(GpuTexture source, int w, int h) {
        releaseTextures();
        var device = RenderSystem.getDevice();
        copy = device.createTexture("ghostvisuals hand copy",
                GpuTexture.USAGE_COPY_DST | GpuTexture.USAGE_TEXTURE_BINDING, source.getFormat(), w, h, 1, 1);
        copyView = device.createTextureView(copy);
        tiles = device.createTexture("ghostvisuals hand tiles",
                GpuTexture.USAGE_RENDER_ATTACHMENT | GpuTexture.USAGE_TEXTURE_BINDING, source.getFormat(),
                Math.max(1, (w + 7) / 8), Math.max(1, (h + 7) / 8), 1, 1);
        tilesView = device.createTextureView(tiles);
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

    private void releaseTextures() {
        close(copyView);
        close(tilesView);
        close(copy);
        close(tiles);
        copyView = tilesView = null;
        copy = tiles = null;
        for (int i = 0; i < aura.length; i++) {
            close(auraView[i]);
            close(aura[i]);
            auraView[i] = null;
            aura[i] = null;
        }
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
