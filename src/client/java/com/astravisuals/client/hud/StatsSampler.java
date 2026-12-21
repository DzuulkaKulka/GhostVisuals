package com.astravisuals.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;

/** Keeps the last ~45 seconds of FPS, ping and speed (one sample every half second) for the home page charts. */
public final class StatsSampler {

    public static final int N = 90;

    private static final float[] FPS = new float[N];
    private static final float[] PING = new float[N];
    private static final float[] SPEED = new float[N];
    private static int count;
    private static long last;

    private StatsSampler() {}

    public static void tick(Minecraft mc) {
        long now = System.nanoTime();
        if (now - last < 500_000_000L) return;
        last = now;

        float ping = 0f;
        if (mc.player != null && mc.getConnection() != null) {
            PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
            if (info != null) ping = Math.max(0, info.getLatency());
        }
        push(FPS, mc.getFps());
        push(PING, ping);
        Runtime rt = Runtime.getRuntime();
        push(SPEED, (rt.totalMemory() - rt.freeMemory()) / (1024f * 1024f));
        if (count < N) count++;
    }

    private static void push(float[] arr, float v) {
        System.arraycopy(arr, 1, arr, 0, N - 1);
        arr[N - 1] = v;
    }

    public static int size() {
        return count;
    }

    /** Newest sample last; only the last {@link #size()} entries are valid. */
    public static float[] fps() {
        return FPS;
    }

    public static float[] ping() {
        return PING;
    }

    public static float[] speed() {
        return SPEED;
    }
}
