package com.astravisuals.client.module.modules.visuals;

import com.astravisuals.client.mixin.SkyTextType;
import com.mojang.blaze3d.PrimitiveTopology;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.ColorTargetState;
import com.mojang.blaze3d.pipeline.DepthStencilState;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.CompareOp;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
//#if 26.2 1.21.11
import net.minecraft.client.model.geom.builders.UVPair;
//#endif
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.BindGroupLayouts;
//#if 26.2 1.21.11
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
//#endif
import net.minecraft.client.renderer.rendertype.RenderSetup;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Vector3f;
//#if 26.2 1.21.11
import org.joml.Vector3fc;
//#endif

import java.util.ArrayList;
import java.util.List;

/** Paints a block of the world in another colour: its own model is drawn over it, slightly larger. */
final class BlockTint {
    private static final RenderPipeline PIPELINE = RenderPipeline.builder()
            .withLocation(Identifier.fromNamespaceAndPath("astravisuals", "pipeline/block_tint"))
            .withBindGroupLayout(BindGroupLayouts.MATRICES_PROJECTION)
            .withBindGroupLayout(BindGroupLayouts.FOG)
            .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
            .withVertexShader(Identifier.fromNamespaceAndPath("astravisuals", "core/block_tint"))
            .withFragmentShader(Identifier.fromNamespaceAndPath("astravisuals", "core/block_tint"))
            .withColorTargetState(new ColorTargetState(BlendFunction.TRANSLUCENT))
            .withDepthStencilState(new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, false))
            .withVertexBinding(0, DefaultVertexFormat.ENTITY)
            .withPrimitiveTopology(PrimitiveTopology.QUADS)
            .withCull(true)
            .build();
    static final RenderType TYPE = SkyTextType.ghost$create("ghost_block_tint", RenderSetup.builder(PIPELINE)
            .withTexture("Sampler0", TextureAtlas.LOCATION_BLOCKS,
                    () -> RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST)).createRenderSetup());

    final BlockPos pos;
    final BlockState state;
    private final List<BakedQuad> quads = new ArrayList<>();
    private final List<Float> light = new ArrayList<>();

    /** Remembers the sides of the block that can be seen, or also the ones around it when it is going to {@code rise}. */
    BlockTint(ClientLevel level, BlockPos pos, boolean rise) {
        this.pos = pos;
        state = level.getBlockState(pos);
//#if 26.2 1.21.11
        List<BlockStateModelPart> parts = new ArrayList<>();
        Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state)
                .collectParts(RandomSource.create(state.getSeed(pos)), parts);
        float own = light(level, pos.above());
        for (BlockStateModelPart part : parts) {
            for (Direction side : Direction.values()) {
                boolean around = rise && side != Direction.DOWN;
                if (!around && !Block.shouldRenderFace(state, level.getBlockState(pos.relative(side)), side)) continue;
                add(part.getQuads(side), Math.max(light(level, pos.relative(side)), around ? own : 0));
            }
            add(part.getQuads(null), own);
        }
    }
//#else
//$         var model = Minecraft.getInstance().getBlockRenderer().getBlockModel(state);
//$         float own = light(level, pos.above());
//$         for (Direction side : Direction.values()) {
//$             boolean around = rise && side != Direction.DOWN;
//$             if (!around && !Block.shouldRenderFace(state, level.getBlockState(pos.relative(side)), side)) continue;
//$             add(model.getQuads(state, side, RandomSource.create(state.getSeed(pos))),
//$                     Math.max(light(level, pos.relative(side)), around ? own : 0));
//$         }
//$         add(model.getQuads(state, null, RandomSource.create(state.getSeed(pos))), own);
//$     }
//#endif

    private void add(List<BakedQuad> more, float around) {
        for (BakedQuad quad : more) {
            quads.add(quad);
            light.add(around * switch (quad.direction()) {
                case UP -> 1f;
                case NORTH, SOUTH -> 0.82f;
                case EAST, WEST -> 0.68f;
                case DOWN -> 0.55f;
            });
        }
    }

    /** The paint shines a little, so it is never black in a cave. */
    private static float light(ClientLevel level, BlockPos at) {
        return 0.62f + 0.38f * level.getRawBrightness(at, level.getSkyDarken()) / 15f;
    }

    boolean isEmpty() {
        return quads.isEmpty();
    }

    /** {@code corner} is the corner of the block relative to the camera, {@code heat} the flash of a fresh colour. */
    void draw(PoseStack.Pose pose, VertexConsumer vc, Vector3f corner, float alpha, float heat, int rgb) {
        // further away the depth buffer is coarser, so the paint has to stand out more
        float lift = 0.002f + corner.length() * 0.0008f, size = 1 + 2 * lift;
        int argb = WorldDraw.argb(alpha, rgb), hot = Math.round(heat * 1000);
        for (int i = 0; i < quads.size(); i++) {
            BakedQuad quad = quads.get(i);
            int bright = Math.round(light.get(i) * 1000);
            // sides inside the block, such as the top of a slab, do not move when it grows
            float x = corner.x + 0.5f + quad.direction().getStepX() * lift, y = corner.y + 0.5f + quad.direction().getStepY() * lift,
                    z = corner.z + 0.5f + quad.direction().getStepZ() * lift;
            for (int k = 0; k < 4; k++) {
//#if 26.2 1.21.11
                Vector3fc p = quad.position(k);
                long uv = quad.packedUV(k);
                vc.addVertex(pose, x + (p.x() - 0.5f) * size, y + (p.y() - 0.5f) * size,
                                z + (p.z() - 0.5f) * size)
                        .setColor(argb).setUv(UVPair.unpackU(uv), UVPair.unpackV(uv)).setUv1(hot, bright).setUv2(0, 0)
//#else
//$                 int[] v = quad.getVertices();
//$                 int at = k * (v.length / 4);
//$                 vc.addVertex(pose, x + (Float.intBitsToFloat(v[at]) - 0.5f) * size, y + (Float.intBitsToFloat(v[at + 1]) - 0.5f) * size,
//$                                 z + (Float.intBitsToFloat(v[at + 2]) - 0.5f) * size)
//$                         .setColor(argb).setUv(Float.intBitsToFloat(v[at + 4]), Float.intBitsToFloat(v[at + 5])).setUv1(hot, bright).setUv2(0, 0)
//#endif
                        .setNormal(0, 1, 0);
            }
        }
    }
}
