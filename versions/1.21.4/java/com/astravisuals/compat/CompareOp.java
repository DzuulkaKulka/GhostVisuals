package com.astravisuals.compat;

/** The newest game counts depth the other way round, so greater there is less here. */
public enum CompareOp {
    ALWAYS_PASS(519), EQUAL(514), GREATER_THAN_OR_EQUAL(515), GREATER_THAN(513), LESS_THAN(516);

    final int gl;

    CompareOp(int gl) {
        this.gl = gl;
    }
}
