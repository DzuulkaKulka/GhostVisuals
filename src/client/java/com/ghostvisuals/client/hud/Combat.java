package com.ghostvisuals.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Combat messages sent by servers ("You are in combat", "Jesteś podczas walki: 15s"), found on a
 * boss bar, in the action bar or in the chat. The mod hides the first two and the island shows them instead;
 * chat messages always stay.
 * Detection and the countdown live here; {@link Island} only draws {@link #active()}, {@link #secondsLeft()}
 * and {@link #sinceMs()}.
 */
public final class Combat {
    /** True while the island is on screen and its "Combat alert" option is on. Written by the HUD manager. */
    public static volatile boolean enabled;

    // words are matched on text without accents, lower case
    private static final Pattern SURE = Pattern.compile(
            "\\b(combattag|combat ?tag(ged)?|in combat|pvp ?tag|walczysz|podczas walki|w trakcie walki|(jestes|bedac) w walce)\\b");
    // these also turn up in quests, skills and boss names, so they need a timer, a logout warning or a very short text
    private static final Pattern MAYBE = Pattern.compile("\\b(combat|tagged|walka|walki|walce)\\b");
    private static final Pattern LOGOUT = Pattern.compile("wylog|logout|log out|antylog|combat ?log");
    private static final Pattern OTHER = Pattern.compile(
            "\\b(boss\\w*|smok\\w*|wither\\w*|event\\w*|xp|exp|lvl?|level|poziom\\w*|skill\\w*|arena|runda|round)\\b"
                    + "|\\d\\s*v\\s*\\d|\\d\\s*/\\s*\\d|\\+\\s*\\d|\\d\\s*%");
    // "you are no longer in combat", "you can now log out"
    private static final Pattern END = Pattern.compile(
            "\\bnie jestes (juz )?(w (trakcie )?(walce|walki)|podczas walki)|\\bwalka (zostala )?zakonczona|\\bkoniec walki|\\bwyszedles z walki"
                    + "|(?<!nie )\\bmozesz (sie )?(juz |bezpiecznie |teraz )*(sie )?(juz |bezpiecznie |teraz )*wylogowac"
                    + "|\\b(no longer|not|left|out of) (in )?combat\\b|\\bcombat (has )?ended|\\bcombat ?tag (has )?(expired|ended)"
                    + "|\\byou (may|can) (now |safely )+log ?out|\\bsafe to log ?out");
    // chat is full of talk about fighting, so only sentences a server says to you count
    private static final Pattern TOLD = Pattern.compile(
            "\\bjestes (teraz |obecnie )?(w (trakcie )?(walce|walki)|podczas walki)|\\bzostales oznaczony|\\brozpoczales walke|\\bnie wylogowuj sie"
                    + "|\\byou( are|'re) (now |currently )?in combat|\\byou( have|'ve)? entered combat"
                    + "|\\byou( are|'re| have been|'ve been) (now )?(combat )?tagged|\\b(do not|don't) log ?out");
    private static final Pattern IF = Pattern.compile("\\b(gdy|jesli|jezeli|kiedy|if|when|while)\\b");
    private static final Pattern WORD = Pattern.compile("\\p{L}+");
    private static final Pattern CLOCK = Pattern.compile("(\\d{1,2}):(\\d{2})");
    private static final Pattern SECS = Pattern.compile("(\\d+(?:[.,]\\d+)?)\\s*(?:s|sek|sec|seconds|second|secs|sekund\\w*)\\b");
    private static final Pattern ANY = Pattern.compile("(\\d+)");

    private static long holdUntil, endNanos, startNanos;
    private static boolean wasActive;
    private static boolean fromBar;
    private static long lastTimed;
    private static float lastTimedSeconds;
    private static LocalPlayer player;

    private static final Pattern CODES = Pattern.compile("\u00a7.");
    private static final Pattern MARKS = Pattern.compile("\\p{M}");
    private static String lastText;
    private static boolean lastMatch;
    private static float lastSeconds;
    private static boolean lastEnd;
    /** Last time an action bar or a boss bar spoke: they know better than the chat. */
    private static long lastBar;

    private Combat() {}

    /** True when the text looks like a combat message. */
    public static boolean matches(String text) {
        if (text == null || text.isBlank()) return false;
        if (!text.equals(lastText)) {
            lastText = text;
            String plain = fold(text);
            lastEnd = end(plain);
            lastMatch = !lastEnd && combat(plain);
            lastSeconds = lastMatch ? seconds(text) : -1f;
        }
        return lastMatch;
    }

    static boolean combat(String text) {
        if (SURE.matcher(text).find() || TOLD.matcher(text).find()) return true;
        if (!MAYBE.matcher(text).find() || OTHER.matcher(text).find()) return false;
        return seconds(text) >= 0f || LOGOUT.matcher(text).find() || WORD.matcher(text).results().count() <= 2;
    }

    static boolean end(String text) {
        return END.matcher(text).find() && timer(text) <= 0f;
    }

    /** An action bar message that is not about being in combat; it may say that combat is over. */
    public static void over(String text) {
        if (text.equals(lastText) && lastEnd) stop();
    }

    /** A message from the server in the chat. It is never hidden. */
    public static void chat(String text) {
        if (!enabled || text == null || text.length() > 140) return;
        String plain = fold(text);
        boolean end = end(plain);
        Matcher told = TOLD.matcher(plain);
        if (!end && !told.find()) return;
        if (written(plain)) return;
        if (end) {
            stop();
            return;
        }
        if (IF.matcher(plain.substring(0, told.start())).find()) return;
        long now = System.nanoTime();
        if (fromBar || lastBar != 0L && now - lastBar < 3_000_000_000L) return;
        float seconds = timer(plain);
        if (seconds > 0f && seconds <= 300f) hold(now, seconds, 0L, true);
        else if (endNanos <= now) hold(now, -1f, 30_000L, false); // no timer: until the server says it is over
    }

    /** Someone's nick followed by a colon or an arrow: a player wrote it, not the server. */
    private static boolean written(String plain) {
        var connection = Minecraft.getInstance().getConnection();
        if (connection == null) return false;
        for (var info : connection.getOnlinePlayers()) {
            String name = info.getProfile().name().toLowerCase(Locale.ROOT);
            for (int at = plain.indexOf(name); at >= 0 && !name.isEmpty(); at = plain.indexOf(name, at + 1)) {
                int next = at + name.length();
                while (next < plain.length() && " ]-)".indexOf(plain.charAt(next)) >= 0) next++;
                if (next < plain.length() && ":>\u00bb\u203a\u2192|".indexOf(plain.charAt(next)) >= 0) return true;
            }
        }
        return false;
    }

    private static void stop() {
        holdUntil = endNanos = lastTimed = lastBar = 0L;
        fromBar = false;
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
        lastBar = now;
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
            stop();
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

    /** Only a real countdown ("0:12", "12 s"), or -1; other numbers do not count. */
    private static float timer(String plain) {
        Matcher m = CLOCK.matcher(plain);
        if (m.find()) return Integer.parseInt(m.group(1)) * 60f + Integer.parseInt(m.group(2));
        m = SECS.matcher(plain);
        return m.find() ? boundedSeconds(m.group(1)) : -1f;
    }

    static float seconds(String text) {
        String t = CODES.matcher(text).replaceAll("").toLowerCase(Locale.ROOT);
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
        String n = MARKS.matcher(Normalizer.normalize(CODES.matcher(s).replaceAll("").toLowerCase(Locale.ROOT), Normalizer.Form.NFD)).replaceAll("");
        return n.replace('\u0142', 'l'); // ł has no decomposition
    }
}
