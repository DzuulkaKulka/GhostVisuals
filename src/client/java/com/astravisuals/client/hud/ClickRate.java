package com.astravisuals.client.hud;

import java.util.ArrayDeque;

/** Single client thread. Count rising edges in the last second. */
public final class ClickRate {
    public static final ClickRate LEFT = new ClickRate(), RIGHT = new ClickRate();
    private final ArrayDeque<Long> times = new ArrayDeque<>();
    private boolean down;

    public void event(boolean pressed, boolean playing, long now) {
        if (pressed && !down && playing) {
            count(now);
            times.addLast(now);
        }
        down = pressed;
    }

    public int count(long now) {
        while (!times.isEmpty() && now - times.peekFirst() >= 1_000_000_000L)
            times.removeFirst();
        return times.size();
    }
}