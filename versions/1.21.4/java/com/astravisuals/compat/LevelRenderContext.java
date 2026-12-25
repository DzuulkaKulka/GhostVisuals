package com.astravisuals.compat;

import com.mojang.blaze3d.vertex.PoseStack;

/** What the effects in the world need to be drawn. */
public record LevelRenderContext(PoseStack poseStack, SubmitNodeCollector submitNodeCollector) {}
