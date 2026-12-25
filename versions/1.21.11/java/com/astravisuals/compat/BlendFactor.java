package com.astravisuals.compat;

import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.platform.DestFactor;
import com.mojang.blaze3d.platform.SourceFactor;

public enum BlendFactor {
    ONE, ZERO, SRC_ALPHA, ONE_MINUS_SRC_ALPHA;

    public static BlendFunction function(BlendFactor source, BlendFactor dest) {
        return new BlendFunction(SourceFactor.valueOf(source.name()), DestFactor.valueOf(dest.name()));
    }
}
