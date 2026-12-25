package com.astravisuals.compat;

public record DepthStencilState(CompareOp depthTest, boolean writeDepth) {
    public static final DepthStencilState DEFAULT = new DepthStencilState(CompareOp.GREATER_THAN_OR_EQUAL, true);
}
