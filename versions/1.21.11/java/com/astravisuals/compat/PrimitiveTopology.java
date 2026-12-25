package com.astravisuals.compat;

import com.mojang.blaze3d.vertex.VertexFormat;

public enum PrimitiveTopology {
    QUADS(VertexFormat.Mode.QUADS), TRIANGLES(VertexFormat.Mode.TRIANGLES), LINES(VertexFormat.Mode.LINES),
    TRIANGLE_FAN(VertexFormat.Mode.TRIANGLE_FAN);

    final VertexFormat.Mode mode;

    PrimitiveTopology(VertexFormat.Mode mode) {
        this.mode = mode;
    }
}
