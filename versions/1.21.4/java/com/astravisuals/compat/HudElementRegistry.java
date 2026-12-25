package com.astravisuals.compat;

import net.fabricmc.fabric.api.client.rendering.v1.HudLayerRegistrationCallback;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;

public final class HudElementRegistry {
    @FunctionalInterface
    public interface Element {
        void render(GuiGraphics ctx, DeltaTracker delta);
    }

    private HudElementRegistry() {}

    public static void addLast(ResourceLocation id, Element element) {
        HudLayerRegistrationCallback.EVENT.register(layers -> layers.addLayer(
                net.fabricmc.fabric.api.client.rendering.v1.IdentifiedLayer.of(id, element::render)));
    }

    public static void attachElementBefore(ResourceLocation before, ResourceLocation id, Element element) {
        HudLayerRegistrationCallback.EVENT.register(layers -> layers.attachLayerBefore(before, id, element::render));
    }
}
