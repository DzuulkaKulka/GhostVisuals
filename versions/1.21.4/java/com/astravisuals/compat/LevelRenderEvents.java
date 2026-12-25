package com.astravisuals.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.client.Minecraft;

import java.util.function.Consumer;

public final class LevelRenderEvents {
    public static final Collect COLLECT_SUBMITS = listener -> WorldRenderEvents.AFTER_ENTITIES.register(world -> {
        var buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        buffers.endBatch();
        PoseStack pose = world.matrixStack() == null ? new PoseStack() : world.matrixStack();
        listener.accept(new LevelRenderContext(pose, new SubmitNodeCollector(buffers)));
        buffers.endBatch();
    });

    private LevelRenderEvents() {}

    public interface Collect {
        void register(Consumer<LevelRenderContext> listener);
    }
}
