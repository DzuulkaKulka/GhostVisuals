package com.astravisuals.compat;

public enum BlendFactor {
    ONE(1), ZERO(0), SRC_ALPHA(770), ONE_MINUS_SRC_ALPHA(771);

    final int gl;

    BlendFactor(int gl) {
        this.gl = gl;
    }

    public static BlendFunction function(BlendFactor source, BlendFactor dest) {
        return new BlendFunction(source.gl, dest.gl, source.gl, dest.gl);
    }
}
