package com.astravisuals.compat;

public record BlendFunction(int source, int dest, int sourceAlpha, int destAlpha) {
    public static final BlendFunction TRANSLUCENT = new BlendFunction(770, 771, 1, 771);
}
