package com.ghostvisuals.client.hud;

import com.ghostvisuals.client.Lang;

import com.ghostvisuals.client.gui.Msdf;
import com.ghostvisuals.client.module.Module;

import java.util.ArrayList;
import java.util.List;

/** Messages for the island and the Notifications element: module toggles, low armor and client info. */
public final class Notifications {

    public enum Kind { MODULE, BLOCKED, DURABILITY, INFO }

    /**
     * @param key    notes with the same key replace each other (switching one module on and off again)
     * @param value  0..1 for notes with a gauge, otherwise -1
     * @param serial grows with every note
     */
    public record Note(Kind kind, String key, String title, String sub, int icon, boolean positive, float value,
                       long serial, long startNanos) {
        public float elapsedMs() {
            return (System.nanoTime() - startNanos) / 1_000_000f;
        }

        /** 0 at the start, 1 when the island's countdown has finished. */
        public float progress() {
            return Math.min(1f, elapsedMs() / DURATION_MS);
        }

        public int color() {
            return switch (kind) {
                case MODULE -> positive ? HudStyle.GREEN : 0xFFA9AAB2;
                case BLOCKED, INFO -> HudStyle.AMBER;
                case DURABILITY -> HudStyle.RED;
            };
        }
    }

    private static final float DURATION_MS = 2600f;
    private static final int KEEP = 8;
    private static final List<Note> recent = new ArrayList<>();
    private static long serial;
    private static boolean suppress;

    private Notifications() {}

    public static boolean isSuppressed() {
        return suppress;
    }

    /** While true (loading configs) toggles do not raise notifications. */
    public static void setSuppressed(boolean value) {
        suppress = value;
    }

    public static void module(Module module, boolean enabled) {
        if (suppress) return;
        int icon = switch (module.getCategory()) {
            case VISUALS -> Msdf.EYE;
            case MOVEMENT -> Msdf.MOVE;
            case PLAYER -> Msdf.SWORDS;
        };
        post(Kind.MODULE, module.getName(), module.getName(), enabled ? Lang.t("Enabled") : Lang.t("Disabled"), icon, enabled, -1f);
    }

    /** Safe mode kept a module off. */
    public static void blocked(String name) {
        if (!suppress) post(Kind.BLOCKED, name, name, Lang.t("Blocked by Safe mode"), Msdf.LOCK, false, -1f);
    }

    public static void durability(String piece, float left) {
        post(Kind.DURABILITY, piece, Lang.t(piece), Lang.t("Low durability"), Msdf.SHIELD, false, Math.clamp(left, 0f, 1f));
    }

    public static void info(String title, String sub) {
        post(Kind.INFO, title, Lang.t(title), sub, Msdf.INFO, false, -1f);
    }

    private static synchronized void post(Kind kind, String key, String title, String sub, int icon, boolean positive, float value) {
        recent.add(note(kind, key, title, sub, icon, positive, value, ++serial));
        if (recent.size() > KEEP) recent.removeFirst();
    }

    static Note note(Kind kind, String key, String title, String sub, int icon, boolean positive, float value, long serial) {
        return new Note(kind, key, title, sub, icon, positive, value, serial, System.nanoTime());
    }

    /** Notes raised after {@code serial}, oldest first. */
    static synchronized List<Note> since(long serial) {
        if (recent.isEmpty() || recent.getLast().serial() <= serial) return List.of();
        List<Note> fresh = new ArrayList<>();
        for (Note n : recent) if (n.serial() > serial) fresh.add(n);
        return fresh;
    }

    /** The newest note while the island still shows it, otherwise null. */
    public static synchronized Note active() {
        Note last = recent.isEmpty() ? null : recent.getLast();
        return last == null || last.progress() >= 1f ? null : last;
    }
}
