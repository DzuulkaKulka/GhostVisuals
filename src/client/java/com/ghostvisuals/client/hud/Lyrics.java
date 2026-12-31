package com.ghostvisuals.client.hud;

import com.google.gson.*;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.regex.*;
import static java.nio.charset.StandardCharsets.UTF_8;

public final class Lyrics {
    private static final Lyrics INSTANCE = new Lyrics();
    public static Lyrics get() { return INSTANCE; }
    public volatile boolean enabled = false;

    private record Song(String title, String artist, int duration) {}
    private record Entry(NavigableMap<Long,String> lines, long expires) {}
    private final Map<Song,Entry> cache = new LinkedHashMap<>(32, .75f, true);
    private boolean busy;
    private static final Pattern TIME = Pattern.compile("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?\\]");
    private Lyrics() {}

    public record Highlight(String text, int start, int end) {}
    private static final Highlight EMPTY = new Highlight("",0,0);
    private record Cue(long time, Highlight word) {}
    private static final Pattern MARK = Pattern.compile("<(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?>");
    private static final Pattern WORD = Pattern.compile("(?U)\\S+");
    private List<Cue> current = List.of();
    private Entry previous;
    private long previousStart = -1;

    public String line(String title, String artist, float positionSec) {
        return highlight(title, artist, positionSec, 0).text();
    }

    public synchronized Highlight highlight(String title, String artist, float positionSec, float duration) {
        if (!enabled || title == null || artist == null || title.isBlank() || artist.isBlank()
                || !Float.isFinite(positionSec) || positionSec < 0) return EMPTY;
        Song song = new Song(title.strip(), artist.strip(), Float.isFinite(duration) ? Math.round(duration) : 0);
        Entry entry = cache.get(song);
        if (entry == null || System.nanoTime() - entry.expires >= 0) {
            if (!busy) {
                busy = true;
                Thread.startVirtualThread(() -> load(song));
            }
            return EMPTY;
        }
        long now = Math.round(positionSec * 1000d);
        var hit = entry.lines.floorEntry(now);
        if (hit == null || hit.getValue().isBlank()) return EMPTY;
        if (entry != previous || hit.getKey() != previousStart) {
            previous = entry;
            previousStart = hit.getKey();
            Long next = entry.lines.higherKey(previousStart);
            long stop = next != null ? next : Math.round(duration*1000d);
            current = cues(hit.getValue(), previousStart, stop);
        }
        for (int i=current.size()-1; i>=0; i--)
            if (now >= current.get(i).time) return current.get(i).word;
        return EMPTY;
    }

    /** Start of each word of the current line, in ms after the line began. */
    public synchronized long[] wordStarts() {
        int n = Math.max(0, current.size() - 2);
        long[] r = new long[n];
        for (int i = 0; i < n; i++) r[i] = Math.max(0, current.get(i + 1).time - previousStart);
        return r;
    }

    public record Verse(String text, String next, long elapsed, long remaining) {}

    public synchronized Verse verse(String title, String artist, float position, float duration) {
        Highlight active = highlight(title, artist, position, duration);
        if (active.text().isBlank()) return null;
        long now = Math.round(position * 1000d);
        var following = previous.lines.higherEntry(previousStart);
        long end = following != null ? following.getKey()
                : duration > 0 ? Math.round(duration * 1000d) : previousStart + 12000;
        if (now >= end) return null;
        String next = following == null ? "" : MARK.matcher(following.getValue()).replaceAll("").strip();
        return new Verse(active.text(), next, now - previousStart, end - now);
    }

    // Enhanced LRC supplies word positions. Plain LRC only bounds the line.
    static List<Cue> cues(String raw, long start, long stop) {
        Matcher marks = MARK.matcher(raw);
        StringBuilder text = new StringBuilder();
        var anchors = new TreeMap<Integer,Long>();
        anchors.put(0,start);
        int last=0;
        while (marks.find()) {
            text.append(raw,last,marks.start());
            long ms = Long.parseLong(marks.group(1))*60000 + Long.parseLong(marks.group(2))*1000
                    + Long.parseLong((Objects.toString(marks.group(3),"")+"000").substring(0,3));
            anchors.put(text.length(),ms);
            last=marks.end();
        }
        String clean = text.append(raw,last,raw.length()).toString();
        if (clean.isBlank()) return List.of();
        long limit = start + Math.max(1800, Math.min(12000, clean.length()*155L));
        anchors.putIfAbsent(clean.length(),stop > start && stop-start <= 12000 ? stop : limit);
        List<Cue> result = new ArrayList<>();
        result.add(new Cue(start,new Highlight(clean,0,0)));
        Matcher words = WORD.matcher(clean);
        while (words.find()) {
            var left = anchors.floorEntry(words.start());
            var right = anchors.higherEntry(words.start());
            double fraction = (words.start()-left.getKey())/(double)(right.getKey()-left.getKey());
            long when = left.getValue()+Math.round(fraction*(right.getValue()-left.getValue()));
            result.add(new Cue(when,new Highlight(clean,words.start(),words.end())));
        }
        result.add(new Cue(anchors.lastEntry().getValue(),new Highlight(clean,0,0)));
        return result;
    }

    private static class Client {
        static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4)).build();
    }

    private void load(Song song) {
        NavigableMap<Long,String> lines = new TreeMap<>();
        try {
            if (!enabled) return;
            // First the exact search; when nothing fits (Spotify and lrclib often name a track or artist
            // differently), search by title alone and accept a close title with a matching length.
            String[] queries = {
                    "track_name=" + URLEncoder.encode(song.title, UTF_8) + "&artist_name=" + URLEncoder.encode(song.artist, UTF_8),
                    "q=" + URLEncoder.encode(song.title, UTF_8)};
            double best = Double.MAX_VALUE;
            for (String query : queries) {
                if (!lines.isEmpty()) break;
                var request = HttpRequest.newBuilder(URI.create("https://lrclib.net/api/search?" + query))
                        .timeout(Duration.ofSeconds(8))
                        .header("User-Agent", "GhostVisuals/1.0 (Minecraft music HUD)").build();
                var response = Client.HTTP.send(request, HttpResponse.BodyHandlers.ofString(UTF_8));
                if (response.statusCode() != 200) continue;
                // lrclib lists several edits of one song; take the length closest to what is playing.
                for (var item : JsonParser.parseString(response.body()).getAsJsonArray()) {
                    var obj = item.getAsJsonObject();
                    var synced = obj.get("syncedLyrics");
                    if (synced == null || synced.isJsonNull()) continue;
                    var foundName = obj.get("trackName");
                    var foundArtist = obj.get("artistName");
                    if (foundName == null || foundName.isJsonNull() || foundArtist == null || foundArtist.isJsonNull()) continue;
                    var length = obj.get("duration");
                    double off = song.duration <= 0 || length == null || length.isJsonNull() ? 0
                            : Math.abs(length.getAsDouble() - song.duration);
                    String foundTitle = foundName.getAsString();
                    boolean exactTitle = song.title.equalsIgnoreCase(foundTitle);
                    boolean artistOk = sameArtist(song.artist, foundArtist.getAsString());
                    if (exactTitle && artistOk) {
                        // normal case
                    } else if (similarTitle(song.title, foundTitle) && song.duration > 0 && off <= 3
                            || exactTitle && song.duration > 0 && off <= 3) {
                        // different artist or title decoration, but the same track length
                    } else {
                        continue;
                    }
                    var file = obj.get("lyricsfile");
                    String words = file == null || file.isJsonNull() ? null : wordMarked(file.getAsString());
                    // Same track length matters most, then real word timings over estimated ones.
                    double score = (off <= 3 ? 0 : off) + (words != null ? 0 : 0.5)
                            + (artistOk ? 0 : 0.2) + (exactTitle ? 0 : 0.1);
                    if (score >= best) continue;
                    var parsed = parse(words != null ? words : synced.getAsString());
                    if (parsed.isEmpty()) continue;
                    lines = parsed;
                    best = score;
                }
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        } catch (java.io.IOException | RuntimeException ignored) {
            // Optional service. Retry later without interrupting rendering.
        } finally {
            synchronized (this) {
                busy = false;
                if (enabled) {
                    cache.put(song, new Entry(lines, System.nanoTime() +
                            Duration.ofMinutes(lines.isEmpty() ? 2 : 120).toNanos()));
                    if (cache.size() > 32) cache.remove(cache.keySet().iterator().next());
                }
            }
        }
    }

    /** Turns LRCLIB's "lyricsfile" word timings into Enhanced LRC; null when no word has a time. */
    static String wordMarked(String yaml) {
        StringBuilder out = new StringBuilder();
        long lineStart = -1;
        String lineText = "";
        StringBuilder line = new StringBuilder();
        boolean any = false, inLines = false, started = false;
        int lineDash = -1;
        String pendingWord = null;
        for (String row : (yaml + "\n  - text: ''\n").split("\\R")) {
            String body = row.stripLeading();
            if (body.isEmpty()) continue;
            int indent = row.length() - body.length();
            if (indent == 0) {
                inLines = body.startsWith("lines:");
                continue;
            }
            if (!inLines) continue;
            boolean dash = body.startsWith("- ");
            if (dash && lineDash < 0) lineDash = indent;
            if (dash && indent == lineDash) {
                if (started && lineStart >= 0) {
                    out.append(stamp(lineStart, '[', ']')).append(line.length() > 0 ? line.toString() : lineText).append('\n');
                }
                started = true;
                lineStart = -1;
                line.setLength(0);
                lineText = "";
                pendingWord = null;
            }
            if (!started) continue;
            boolean deep = indent > lineDash + 2 || dash && indent > lineDash;
            String rest = dash ? body.substring(2).stripLeading() : body;
            int colon = rest.indexOf(':');
            if (colon < 0) continue;
            String key = rest.substring(0, colon);
            String value = rest.substring(colon + 1);
            if (key.equals("text")) {
                if (deep) pendingWord = unquote(value); else lineText = unquote(value);
            } else if (key.equals("start_ms")) {
                long ms;
                try { ms = Long.parseLong(value.strip()); } catch (NumberFormatException e) { continue; }
                if (deep) {
                    if (pendingWord != null) {
                        line.append(stamp(ms, '<', '>')).append(pendingWord);
                        pendingWord = null;
                        any = true;
                    }
                } else {
                    lineStart = ms;
                }
            }
        }
        return any ? out.toString() : null;
    }

    private static String stamp(long ms, char open, char close) {
        return String.format(java.util.Locale.ROOT, "%c%02d:%02d.%03d%c", open, ms / 60000, ms / 1000 % 60, ms % 1000, close);
    }

    private static String unquote(String raw) {
        String v = raw.strip();
        if (v.length() >= 2 && v.startsWith("'") && v.endsWith("'")) return v.substring(1, v.length() - 1).replace("''", "'");
        if (v.length() >= 2 && v.startsWith("\"") && v.endsWith("\""))
            return v.substring(1, v.length() - 1).replace("\\\"", "\"").replace("\\\\", "\\");
        return v;
    }

    /** Titles equal once decorations such as "video", "official" or "(feat. x)" are dropped. */
    static boolean similarTitle(String played, String found) {
        String a = titleKey(played), b = titleKey(found);
        return !a.isEmpty() && !b.isEmpty() && (a.equals(b) || a.length() >= 5 && b.length() >= 5 && (a.contains(b) || b.contains(a)));
    }

    private static String titleKey(String title) {
        return title.toLowerCase(java.util.Locale.ROOT)
                .replaceAll("[\\(\\[].*?[\\)\\]]", " ")
                .replaceAll("\\b(official|video|audio|lyrics?|visualizer|remaster(ed)?|remix|version|hd)\\b", " ")
                .replaceAll("[^\\p{L}\\p{N}]+", " ").strip();
    }

    /** "Cheatz" must match "Cheatz - Topic", and "A, B" must match "A". */
    static boolean sameArtist(String played, String found) {
        String a = artistKey(played), b = artistKey(found);
        if (a.isEmpty() || b.isEmpty()) return false;
        return a.equals(b) || a.startsWith(b + ",") || b.startsWith(a + ",") || a.contains(b) && b.length() >= 3 || b.contains(a) && a.length() >= 3;
    }

    private static String artistKey(String name) {
        return name.toLowerCase(java.util.Locale.ROOT).replaceAll("\\s*-\\s*topic$", "")
                .replaceAll("\\s*(,|&|;| feat\\.? | ft\\.? | x )\\s*", ",").strip();
    }

    static NavigableMap<Long,String> parse(String text) {
        var result = new TreeMap<Long,String>();
        for (String row : text.split("\\R")) {
            Matcher m = TIME.matcher(row.strip());
            List<Long> times = new ArrayList<>();
            int end = 0;
            while (m.find() && m.start() == end) {
                String fraction = Objects.toString(m.group(3), "") + "000";
                times.add(Long.parseLong(m.group(1))*60000 + Long.parseLong(m.group(2))*1000
                        + Long.parseLong(fraction.substring(0,3)));
                end = m.end();
            }
            String value = row.strip().substring(end).strip();
            for (long time : times) result.put(time, value);
        }
        return result;
    }
}
