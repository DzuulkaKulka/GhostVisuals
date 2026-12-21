package com.astravisuals.client.hud;

/** The single notification shown by the island (module enabled / disabled). */
public final class Notifications {

    public record Note(String title, String sub, boolean positive, long startNanos, long durationMs) {
        public float elapsedMs() {
            return (System.nanoTime() - startNanos) / 1_000_000f;
        }

        /** 0 at the start, 1 when the countdown has finished. */
        public float progress() {
            return Math.min(1f, elapsedMs() / durationMs);
        }
    }

    private static final long DURATION_MS = 2600L;
    private static Note current;
    private static boolean suppress;

    private Notifications() {}

    public static boolean isSuppressed() {
        return suppress;
    }

    /** While true (loading configs) toggles do not raise notifications. */
    public static void setSuppressed(boolean value) {
        suppress = value;
    }

    public static void module(String name, boolean enabled) {
        if (suppress) return;
        current = new Note(name, enabled ? "On" : "Off", enabled, System.nanoTime(), DURATION_MS);
    }

    public static void custom(String title, String sub, boolean positive) {
        current = new Note(title, sub, positive, System.nanoTime(), DURATION_MS);
    }

    /** The note that is currently displayed (null once it has expired). */
    public static Note active() {
        if (current != null && current.elapsedMs() > current.durationMs()) current = null;
        return current;
    }
}
