package com.astravisuals.compat;

import com.astravisuals.client.gui.PlayerMarks;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexMultiConsumer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;

/** Everything that is drawn through this is also drawn as a mark of a player. */
public record MarkBuffers(MultiBufferSource game) implements MultiBufferSource {
    // of its own: the game's may hold only one unfinished shape
    private static MultiBufferSource.BufferSource marks;

    @Override
    public VertexConsumer getBuffer(RenderType type) {
        VertexConsumer drawn = game.getBuffer(type);
        RenderType mark = PlayerMarks.markFor(type);
        if (mark == null) return drawn;
        if (marks == null) marks = MultiBufferSource.immediate(new ByteBufferBuilder(65536));
        return VertexMultiConsumer.create(marks.getBuffer(mark), drawn);
    }

    public static void finish() {
        if (marks != null) marks.endBatch();
    }
}
