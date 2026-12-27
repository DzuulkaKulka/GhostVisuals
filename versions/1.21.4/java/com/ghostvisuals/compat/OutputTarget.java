package com.ghostvisuals.compat;

import com.mojang.blaze3d.pipeline.RenderTarget;

import java.util.function.Supplier;

public record OutputTarget(String name, Supplier<RenderTarget> target) {}
