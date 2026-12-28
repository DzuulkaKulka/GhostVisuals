package com.ghostvisuals.client.emote;

/** A limb of a model that can bend at the elbow or the knee. */
public interface Bendable {
    /** {@code angle} in radians, {@code joint} in pixels below the top of the limb. */
    void ghostvisuals$bend(float angle, float joint);

    float ghostvisuals$bent();

    float ghostvisuals$joint();
}
