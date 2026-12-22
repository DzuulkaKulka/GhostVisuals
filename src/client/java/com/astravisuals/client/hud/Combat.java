package com.astravisuals.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Combat messages sent by servers ("You are in combat", "Jesteś podczas walki: 15s"), found on a
 * boss bar or in the action bar. The mod hides that message and the island shows it instead.
 * Detection and the countdown live here; {@link Island} only draws {@link #active()}, {@link #secondsLeft()}
 * and {@link #sinceMs()}.
 */
public final class Combat {
    /** True while the island is on screen and its "Combat alert" option is on. Written by the HUD manager. */
    public static volatile boolean enabled;

    // words are matched on text without accents, lower case
    private static final Pattern WORDS = Pattern.compile(
            "\\b(combat|combattag|combat tag|tagged|walka|walki|walce|walczysz|podczas walki|w trakcie walki|pvp tag)\\b");
    private static final Pattern CLOCK = Pattern.compile("(\\d{1,2}):(\\d{2})");
    private static final Pattern SECS = Pattern.compile("(\\d+(?:[.,]\\d+)?)\\s*(?:s|sek|sec|seconds|second|secs)\\b");
    private static final Pattern ANY = Pattern.compile("(\\d+)");

    private static long holdUntil, endNanos, startNanos;
    private static boolean wasActive;
    private static boolean fromBar;
    private static long lastTimed;
    private static float lastTimedSeconds;
    private static LocalPlayer player;

    private static final Pattern MARKS = Pattern.compile("\\p{M}");
    private static String lastText;
    private static boolean lastMatch;
    private static float lastSeconds;

    private Combat() {}

    /** True when the text looks like a combat message. */
    public static boolean matches(String text) {
        if (text == null || text.isBlank()) return false;
        if (!text.equals(lastText)) {
            lastText = text;
            lastMatch = WORDS.matcher(fold(text)).find();
            lastSeconds = lastMatch ? seconds(text) : -1f;
        }
        return lastMatch;
    }

    /** Registers an action bar message; it keeps the combat state alive for {@code graceMs} (and for any timer in the text). */
    public static void seen(String text, long graceMs) {
        long now = System.nanoTime();
        float seconds = text.equals(lastText) ? lastSeconds : seconds(text);
        // a counter the server resends every second: once it stops coming, combat is over
        boolean live = seconds >= 0f && lastTimed != 0L && now - lastTimed < graceMs * 1_000_000L
                && seconds != lastTimedSeconds;
        if (seconds >= 0f) {
            lastTimed = now;
            lastTimedSeconds = seconds;
        }
        hold(now, seconds, graceMs, !live);
        fromBar = false;
    }

    /** Registers a matching boss bar. It only lasts as long as the bar itself, see {@link #barGone()}. */
    public static void seenBar(String text, long graceMs) {
        hold(System.nanoTime(), text.equals(lastText) ? lastSeconds : seconds(text), graceMs, true);
        fromBar = true;
    }

    /** No combat boss bar is left, so a timer read from one must not keep counting. */
    public static void barGone() {
        if (!fromBar) return;
        fromBar = false;
        holdUntil = Math.min(holdUntil, System.nanoTime() + 400_000_000L);
        endNanos = 0L;
    }

    private static void hold(long now, float seconds, long graceMs, boolean wholeTimer) {
        holdUntil = now + graceMs * 1_000_000L;
        if (seconds >= 0f) {
            endNanos = now + (long) (seconds * 1.0e9f);
            if (wholeTimer) holdUntil = Math.max(holdUntil, endNanos);
        } else {
            endNanos = 0L;
        }
    }

    /** Death, respawn or leaving the server ends combat. */
    private static void checkPlayer() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer now = mc.player;
        if (now == null || now.isDeadOrDying() || now != player) {
            holdUntil = endNanos = lastTimed = 0L;
            fromBar = false;
        }
        player = now;
    }

    /** True while a combat message is (or just was) shown by the server. */
    public static boolean active() {
        checkPlayer();
        boolean on = enabled && System.nanoTime() < holdUntil;
        if (on && !wasActive) startNanos = System.nanoTime();
        wasActive = on;
        return on;
    }

    /** Seconds left according to the message, or -1 when it has no timer. */
    public static float secondsLeft() {
        if (endNanos == 0L) return -1f;
        return Math.max(0f, (endNanos - System.nanoTime()) / 1.0e9f);
    }

    /** Milliseconds since combat started (for the intro animation). */
    public static float sinceMs() {
        return (System.nanoTime() - startNanos) / 1.0e6f;
    }

    static float seconds(String text) {
        String t = text.toLowerCase(Locale.ROOT);
        Matcher m = CLOCK.matcher(t);
        if (m.find()) return Integer.parseInt(m.group(1)) * 60f + Integer.parseInt(m.group(2));
        m = SECS.matcher(t);
        if (m.find()) return boundedSeconds(m.group(1));
        m = ANY.matcher(t);
        if (m.find()) return boundedSeconds(m.group(1));
        return -1f;
    }

    private static float boundedSeconds(String raw) {
        if (raw.length() > 12) return -1f;
        float value = Float.parseFloat(raw.replace(',', '.'));
        return value <= 86400f ? value : -1f;
    }

    private static String fold(String s) {
        String n = MARKS.matcher(Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)).replaceAll("");
        return n.replace('\u0142', 'l'); // ł has no decomposition
    }
}
