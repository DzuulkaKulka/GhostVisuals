package com.astravisuals.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;

/** Draws at once what the newest game would put aside for later. */
public record SubmitNodeCollector(MultiBufferSource buffers) {
    @FunctionalInterface
    public interface Draw {
        void render(PoseStack.Pose pose, VertexConsumer vc);
    }

    public SubmitNodeCollector order(int order) {
        // everything of one type waits together, so a new order starts after the types before it
        if (order != 0 && buffers instanceof MultiBufferSource.BufferSource source) source.endLastBatch();
        return this;
    }

    public void submitCustomGeometry(PoseStack pose, RenderType type, Draw draw) {
        draw.render(pose.last(), buffers.getBuffer(type));
    }
}
