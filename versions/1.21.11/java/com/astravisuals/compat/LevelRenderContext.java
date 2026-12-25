package com.astravisuals.compat;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.SubmitNodeCollector;

/** What the effects in the world need to be drawn. */
public record LevelRenderContext(PoseStack poseStack, SubmitNodeCollector submitNodeCollector) {}
