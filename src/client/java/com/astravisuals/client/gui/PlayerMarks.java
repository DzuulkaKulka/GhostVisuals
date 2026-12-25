package com.astravisuals.client.gui;

import com.astravisuals.client.mixin.RenderSetupAccessor;
import com.astravisuals.client.mixin.RenderTypeAccessor;
import com.astravisuals.client.module.modules.visuals.PlayerChams;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.rendertype.OutputTarget;
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import org.joml.Vector4f;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Draws the models of other players a second time into a private target, so chams know where they are.
 * The target has its own depth; the paint pass compares it with the world's to leave hidden parts alone.
 */
public final class PlayerMarks {

    private static final RenderPipeline PIPELINE = RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath("astravisuals", "pipeline/player_mark"))
            .withVertexShader(Identifier.fromNamespaceAndPath("astravisuals", "core/player_mark"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("astravisuals", "core/player_mark"))
            .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexBinding(0, DefaultVertexFormat.ENTITY)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withDepthStencilState(DepthStencilState.DEFAULT)
            .withColorTargetState(ColorTargetState.DEFAULT)
            .withCull(false)
            .build();
    private static final OutputTarget OUTPUT = new OutputTarget("ghostvisuals_players", () -> PlayerMarks.target);
    private static final Map<Identifier, RenderType> BY_TEXTURE = new HashMap<>();
    private static final Map<RenderType, Optional<RenderType>> BY_SOURCE = new IdentityHashMap<>();

    private static TextureTarget target;
    private static boolean world;
    private static boolean player;
    private static long lastMarked;

    private PlayerMarks() {}

    /** Start of the level render: empty the target. */
    public static void begin() {
        world = false;
        player = false;
        if (PlayerChams.active() == null) return;
        RenderTarget main = Minecraft.getInstance().gameRenderer.mainRenderTarget();
        if (main.getColorTexture() == null) return;
        int w = main.width, h = main.height;
        if (target == null) {
            target = new TextureTarget("ghostvisuals players", w, h, true, main.getColorTexture().getFormat());
        } else if (target.width != w || target.height != h) {
            target.resize(w, h);
        }
        RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(
//#if 26.2
                target.getColorTexture(), new Vector4f(), target.getDepthTexture(), 0.0);
//#else
//$                target.getColorTexture(), 0, target.getDepthTexture(), 1.0);
//#endif
        world = true;
    }

    /** The level is drawn; returns the marks while there are players or their trail is still fading. */
    static RenderTarget finish() {
        boolean marked = world && System.nanoTime() - lastMarked < 2_000_000_000L;
        world = false;
        return marked ? target : null;
    }

    public static void player(boolean rendering) {
        player = rendering && world;
    }

    /** The marker to draw alongside a model, or null when this submission is not part of another player. */
    public static RenderType markFor(RenderType source) {
        if (!player || source.outputTarget() == OUTPUT) return null;
        RenderType mark = BY_SOURCE.computeIfAbsent(source, PlayerMarks::create).orElse(null);
        if (mark != null) lastMarked = System.nanoTime();
        return mark;
    }

    private static Optional<RenderType> create(RenderType source) {
//#if 26.2 1.21.11
        try {
            RenderSetup setup = ((RenderTypeAccessor) (Object) source).astravisuals$setup();
            Object binding = ((RenderSetupAccessor) (Object) setup).astravisuals$textures().get("Sampler0");
            if (binding == null) return Optional.empty();
            Identifier texture = null;
            for (var part : binding.getClass().getRecordComponents()) {
                if (part.getType() != Identifier.class) continue;
                part.getAccessor().setAccessible(true);
                texture = (Identifier) part.getAccessor().invoke(binding);
            }
//#else
//$             Identifier texture = com.astravisuals.compat.PipelineType.texture(source);
//#endif
            if (texture == null) return Optional.empty();
            // an enchantment glint covers the whole model, holes included
            if (texture.getPath().contains("glint")) return Optional.empty();
            return Optional.of(BY_TEXTURE.computeIfAbsent(texture, id -> RenderTypeAccessor.astravisuals$create(
                    "ghostvisuals_player_mark",
                    RenderSetup.builder(PIPELINE).withTexture("Sampler0", id).setOutputTarget(OUTPUT)
                            .createRenderSetup())));
//#if 26.2 1.21.11
        } catch (ReflectiveOperationException e) {
            com.astravisuals.AstraMod.LOGGER.warn("Player Chams cannot read a texture", e);
            return Optional.empty();
        }
//#endif
    }
}
