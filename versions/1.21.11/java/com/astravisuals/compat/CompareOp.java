package com.astravisuals.compat;

import com.mojang.blaze3d.platform.DepthTestFunction;

/** The newest game counts depth the other way round, so greater there is less here. */
public enum CompareOp {
    ALWAYS_PASS(DepthTestFunction.NO_DEPTH_TEST),
    EQUAL(DepthTestFunction.EQUAL_DEPTH_TEST),
    GREATER_THAN_OR_EQUAL(DepthTestFunction.LEQUAL_DEPTH_TEST),
    GREATER_THAN(DepthTestFunction.LESS_DEPTH_TEST),
    LESS_THAN(DepthTestFunction.GREATER_DEPTH_TEST);

    final DepthTestFunction old;

    CompareOp(DepthTestFunction old) {
        this.old = old;
    }
}
