package com.astravisuals.compat;

import java.util.List;

public final class RenderPipelines {
    public static final RenderPipeline.Snippet MATRICES_FOG_SNIPPET =
            new RenderPipeline.Snippet(List.of(BindGroupLayouts.MATRICES_PROJECTION, BindGroupLayouts.FOG));

    private RenderPipelines() {}
}
