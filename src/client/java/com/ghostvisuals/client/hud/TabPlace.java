package com.ghostvisuals.client.hud;

/** Where the player list (Tab) goes while the island is in its way. */
public final class TabPlace {
    /** First pixel of the vanilla list. */
    public static final float TOP = 9f;
    private static final float GAP = 5f, EDGE = 28f, SMALLEST = 0.6f;

    private static float shift, scale = 1f;
    private static long last;
    /** Size of the list as it was last drawn, and as it is being drawn now. */
    private static float left, right, bottom;
    private static float nowLeft, nowRight, nowBottom;

    private TabPlace() {}

    public static float shift() { return shift; }

    public static float scale() { return scale; }

    public static void begin(Island island, int screenW, int screenH) {
        long now = System.nanoTime();
        float dt = (now - last) / 1_000_000_000f;
        boolean opened = dt > 0.2f;
        last = now;
        nowLeft = screenW;
        nowRight = nowBottom = 0f;

        float want = 0f;
        if (island.pushesTab(now)) {
            float under = island.dy + island.sh() + GAP;
            boolean beside = bottom > 0f && (island.dx > right || island.dx + island.sw() < left);
            boolean lower = bottom > 0f && island.dy > bottom;
            // an island placed far down the screen would push the list out of it
            if (!beside && !lower && under < screenH * 0.45f) want = Math.max(0f, under - TOP);
        }
        // the list opens in its place and then follows the island when that grows
        shift = opened ? want : shift + (want - shift) * (1f - (float) Math.exp(-18f * dt));
        if (Math.abs(want - shift) < 0.05f) shift = want;

        // a long list still has to fit above the hotbar
        float room = screenH - EDGE - TOP - shift, size = bottom - TOP;
        scale = shift > 0f && size > room ? Math.max(SMALLEST, room / size) : 1f;
    }

    public static void part(int x0, int x1, int y1) {
        nowLeft = Math.min(nowLeft, x0);
        nowRight = Math.max(nowRight, x1);
        nowBottom = Math.max(nowBottom, y1);
    }

    public static void end() {
        left = nowLeft;
        right = nowRight;
        bottom = nowBottom;
    }
}
