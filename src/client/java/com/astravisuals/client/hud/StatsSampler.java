package com.astravisuals.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.PlayerInfo;

/** Keeps the last ~15 seconds of FPS, ping and memory (one sample every 0.1 s) for the home page charts. */
public final class StatsSampler {

    public static final int N = 150;
    private static final long STEP = 100_000_000L;

    private static final float[] FPS = new float[N];
    private static final float[] PING = new float[N];
    private static final float[] SPEED = new float[N];
    private static int count;
    private static long last;

    private StatsSampler() {}

    /** Frames and time of the last five steps: FPS over half a second, refreshed every step. */
    private static final int[] FRAMES = new int[5];
    private static final long[] TIMES = new long[5];
    private static int frames, slot;

    /** Called once per rendered frame. */
    public static void frame() {
        frames++;
        long now = System.nanoTime();
        if (last == 0L) {
            last = now;
            frames = 0;
            return;
        }
        if (now - last < STEP) return;
        FRAMES[slot] = frames;
        TIMES[slot] = now - last;
        slot = (slot + 1) % FRAMES.length;
        frames = 0;
        // keep a steady 0.1 s rhythm, but do not try to catch up after a freeze
        last = now - last > STEP * 2 ? now : last + STEP;

        long time = 0L;
        int total = 0;
        for (int i = 0; i < FRAMES.length; i++) {
            total += FRAMES[i];
            time += TIMES[i];
        }
        Minecraft mc = Minecraft.getInstance();
        float ping = 0f;
        if (mc.player != null && mc.getConnection() != null) {
            PlayerInfo info = mc.getConnection().getPlayerInfo(mc.player.getUUID());
            if (info != null) ping = Math.max(0, info.getLatency());
        }
        Runtime rt = Runtime.getRuntime();
        push(FPS, total * 1e9f / Math.max(1L, time), .5f);
        push(PING, ping, .2f);
        push(SPEED, (rt.totalMemory() - rt.freeMemory()) / (1024f * 1024f), .12f);
        if (count < N) count++;
    }

    /** 0..1: how far we are towards the next sample, so the charts can scroll between samples. */
    public static float phase() {
        return Math.clamp((System.nanoTime() - last) / (float) STEP, 0f, 1f);
    }

    /** Appends a sample eased towards the raw value, so the line moves instead of jittering. */
    private static void push(float[] arr, float v, float ease) {
        float prev = arr[N - 1];
        System.arraycopy(arr, 1, arr, 0, N - 1);
        arr[N - 1] = count == 0 || prev == 0f ? v : prev + (v - prev) * ease;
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
