package com.astravisuals.compat;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.navigation.ScreenRectangle;

/** One shape on the screen. */
public interface GuiElementRenderState {
    void buildVertices(VertexConsumer vc);

    RenderPipeline pipeline();

    TextureSetup textureSetup();

    ScreenRectangle scissorArea();

    ScreenRectangle bounds();
}
