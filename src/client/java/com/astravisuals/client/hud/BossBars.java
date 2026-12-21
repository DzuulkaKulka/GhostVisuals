package com.astravisuals.client.hud;

/** Boss bars currently shown by the server and what the island does about them. */
public final class BossBars {
    public static final int BELOW = 0, HIDE_BARS = 1, HIDE_ISLAND = 2, IGNORE = 3;
    /** Number of active boss bars (written by the render mixin). */
    public static volatile int count;
    /** Island option (written by the island each frame). */
    public static volatile int mode = IGNORE;

    private BossBars() {}

    public static boolean active() { return count > 0; }

    /** Y of the first free pixel under the vanilla boss bars (they stack every 19 px and stop at a third of the screen). */
    public static float bottom(int screenH) {
        int rows = Math.min(count, Math.max(1, (int) Math.ceil((screenH / 3f - 12f) / 19f)));
        return 12f + 19f * (rows - 1) + 5f + 4f;
    }
}
