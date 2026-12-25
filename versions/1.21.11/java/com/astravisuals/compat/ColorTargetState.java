package com.astravisuals.compat;

import com.mojang.blaze3d.pipeline.BlendFunction;
import java.util.Optional;

public record ColorTargetState(Optional<BlendFunction> blendFunction, Object format, int writeMask) {
    public static final int WRITE_NONE = 0;
    public static final ColorTargetState DEFAULT = new ColorTargetState(Optional.empty(), null, 15);

    public ColorTargetState(BlendFunction blend) {
        this(Optional.of(blend), null, 15);
    }
}
