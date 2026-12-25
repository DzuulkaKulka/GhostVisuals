package com.astravisuals.compat;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;

import java.util.function.Consumer;

public final class LevelRenderEvents {
    public static final Collect COLLECT_SUBMITS = listener -> WorldRenderEvents.BEFORE_ENTITIES.register(
            world -> listener.accept(new LevelRenderContext(world.matrices(), world.commandQueue())));

    private LevelRenderEvents() {}

    public interface Collect {
        void register(Consumer<LevelRenderContext> listener);
    }
}
