package com.ghostvisuals.client.crosshair;

import java.io.ByteArrayOutputStream;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Base64;
import java.util.function.IntConsumer;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/** The drawing of a crosshair: a square of ARGB pixels (0 = nothing there) and the ways to change it. */
public final class CrosshairArt {
    public static final int N = 25, CELLS = N * N;
    private static final String TAG = "GVC1-";

    private CrosshairArt() {}

    public static int at(int x, int y) {
        return y * N + x;
    }

    private static void plot(int x, int y, IntConsumer out) {
        if (x >= 0 && y >= 0 && x < N && y < N) out.accept(at(x, y));
    }

    /** The cell and its reflections: bit 1 mirrors left to right, bit 2 top to bottom. */
    public static void mirrored(int cell, int mirror, IntConsumer out) {
        int x = cell % N, y = cell / N;
        out.accept(cell);
        if ((mirror & 1) != 0) out.accept(at(N - 1 - x, y));
        if ((mirror & 2) != 0) out.accept(at(x, N - 1 - y));
        if (mirror == 3) out.accept(at(N - 1 - x, N - 1 - y));
    }

    public static void line(int from, int to, IntConsumer out) {
        int x = from % N, y = from / N, x1 = to % N, y1 = to / N;
        int dx = Math.abs(x1 - x), dy = -Math.abs(y1 - y), sx = x < x1 ? 1 : -1, sy = y < y1 ? 1 : -1, err = dx + dy;
        while (true) {
            plot(x, y, out);
            if (x == x1 && y == y1) return;
            int e2 = 2 * err;
            if (e2 >= dy) {
                err += dy;
                x += sx;
            }
            if (e2 <= dx) {
                err += dx;
                y += sy;
            }
        }
    }

    public static void box(int from, int to, IntConsumer out) {
        int x0 = Math.min(from % N, to % N), x1 = Math.max(from % N, to % N);
        int y0 = Math.min(from / N, to / N), y1 = Math.max(from / N, to / N);
        for (int x = x0; x <= x1; x++) {
            plot(x, y0, out);
            plot(x, y1, out);
        }
        for (int y = y0; y <= y1; y++) {
            plot(x0, y, out);
            plot(x1, y, out);
        }
    }

    /** The outline of the ellipse that fits between two corners. */
    public static void ellipse(int from, int to, IntConsumer out) {
        double x0 = Math.min(from % N, to % N), x1 = Math.max(from % N, to % N);
        double y0 = Math.min(from / N, to / N), y1 = Math.max(from / N, to / N);
        double cx = (x0 + x1) / 2, cy = (y0 + y1) / 2, rx = (x1 - x0) / 2, ry = (y1 - y0) / 2;
        if (rx < 1 || ry < 1) {
            box(from, to, out);
            return;
        }
        // from both axes, so neither the flat nor the steep parts have holes
        for (int x = (int) x0; x <= x1; x++) {
            double d = ry * Math.sqrt(Math.max(0, 1 - (x - cx) * (x - cx) / (rx * rx)));
            plot(x, (int) Math.ceil(cy - d - .5), out);
            plot(x, (int) Math.floor(cy + d + .5), out);
        }
        for (int y = (int) y0; y <= y1; y++) {
            double d = rx * Math.sqrt(Math.max(0, 1 - (y - cy) * (y - cy) / (ry * ry)));
            plot((int) Math.ceil(cx - d - .5), y, out);
            plot((int) Math.floor(cx + d + .5), y, out);
        }
    }

    /** Pours a colour over the touching cells of one colour. */
    public static void fill(int[] art, int cell, int color) {
        int old = art[cell];
        if (old == color) return;
        ArrayDeque<Integer> todo = new ArrayDeque<>();
        todo.add(cell);
        art[cell] = color;
        while (!todo.isEmpty()) {
            int c = todo.remove(), x = c % N, y = c / N;
            for (int i = 0; i < 4; i++) {
                int nx = x + (i == 0 ? 1 : i == 1 ? -1 : 0), ny = y + (i == 2 ? 1 : i == 3 ? -1 : 0);
                if (nx < 0 || ny < 0 || nx >= N || ny >= N || art[at(nx, ny)] != old) continue;
                art[at(nx, ny)] = color;
                todo.add(at(nx, ny));
            }
        }
    }

    /** Moved by whole cells; what leaves on one side is gone. */
    public static int[] moved(int[] art, int dx, int dy) {
        int[] out = new int[CELLS];
        for (int y = 0; y < N; y++) {
            for (int x = 0; x < N; x++) {
                if (x - dx >= 0 && x - dx < N && y - dy >= 0 && y - dy < N) out[at(x, y)] = art[at(x - dx, y - dy)];
            }
        }
        return out;
    }

    public static boolean empty(int[] art) {
        for (int c : art) if (c >>> 24 != 0) return false;
        return true;
    }

    // ── Text form, for configs and for sharing ────────────────────────

    public static String write(int[] art) {
        byte[] raw = new byte[CELLS * 4];
        for (int i = 0; i < CELLS; i++) for (int b = 0; b < 4; b++) raw[i * 4 + b] = (byte) (art[i] >>> 24 - b * 8);
        Deflater d = new Deflater(9, true);
        d.setInput(raw);
        d.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] part = new byte[512];
        while (!d.finished()) out.write(part, 0, d.deflate(part));
        d.end();
        return TAG + Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray());
    }

    /** The drawing in the text, or null when it is not one. */
    public static int[] read(String text) {
        String t = text == null ? "" : text.trim();
        if (!t.startsWith(TAG) || t.length() > 8000) return null;
        Inflater inf = new Inflater(true);
        try {
            inf.setInput(Base64.getUrlDecoder().decode(t.substring(TAG.length())));
            byte[] raw = new byte[CELLS * 4 + 1];
            int size = 0;
            while (size < raw.length && !inf.finished()) {
                int n = inf.inflate(raw, size, raw.length - size);
                if (n == 0) break;
                size += n;
            }
            if (size != CELLS * 4 || !inf.finished()) return null;
            int[] art = new int[CELLS];
            for (int i = 0; i < raw.length - 1; i++) art[i / 4] |= (raw[i] & 0xFF) << 24 - i % 4 * 8;
            for (int i = 0; i < CELLS; i++) if (art[i] >>> 24 == 0) art[i] = 0;
            return art;
        } catch (IllegalArgumentException | DataFormatException e) {
            return null;
        } finally {
            inf.end();
        }
    }

    // ── Ready ones ────────────────────────────────────────────────────

    private static final String[] PRESETS = {
            "....#....|....#....|....#....|....#....|#########|....#....|....#....|....#....|....#....",
            "..#..|..#..|#####|..#..|..#..",
            "###|###|###",
            "....#....|....#....|....#....|.........|###...###|.........|....#....|....#....|....#....",
            "....#....|....#....|....#....|.........|###.#.###|.........|....#....|....#....|....#....",
            ".........|.........|.........|.........|###.#.###|.........|....#....|....#....|....#....",
            "#.....#|.#...#.|..#.#..|...#...|..#.#..|.#...#.|#.....#",
            "#.....#|.#...#.|.......|...#...|.......|.#...#.|#.....#",
            "...###...|..#...#..|.#.....#.|#.......#|#...#...#|#.......#|.#.....#.|..#...#..|...###...",
            "###...###|#.......#|#.......#|.........|....#....|.........|#.......#|#.......#|###...###",
            "....#....|...#.#...|..#...#..|.#.....#.|#...#...#|.#.....#.|..#...#..|...#.#...|....#....",
            ".........|.........|.........|.........|....#....|...#.#...|..#...#..|.#.....#.|#.......#",
            ".##.##.|#######|#######|#######|.#####.|..###..|...#...",
            "..#####..|.#######.|#########|#..###..#|#..###..#|#########|#########|#########|#.##.##.#",
    };

    public static int presets() {
        return PRESETS.length;
    }

    public static int[] preset(int index, int color) {
        String[] rows = PRESETS[index].split("\\|");
        int[] art = new int[CELLS];
        int top = (N - rows.length) / 2, left = (N - rows[0].length()) / 2;
        for (int y = 0; y < rows.length; y++) {
            for (int x = 0; x < rows[y].length(); x++) if (rows[y].charAt(x) == '#') art[at(left + x, top + y)] = color;
        }
        return art;
    }

    // ── Rectangles to draw ────────────────────────────────────────────

    /** Runs of one colour as x, y, width, ARGB. With an outline, cells next to a pixel get it (the grid grows by one). */
    public static int[] runs(int[] art, boolean outline) {
        int[] out = new int[(N + 2) * (N + 2) * 4];
        int n = 0;
        for (int y = -1; y <= N; y++) {
            int from = -1, color = 0;
            for (int x = -1; x <= N + 1; x++) {
                int c = x > N ? 0 : color(art, x, y, outline);
                if (c == color) continue;
                if (color != 0) {
                    out[n++] = from;
                    out[n++] = y;
                    out[n++] = x - from;
                    out[n++] = color;
                }
                from = x;
                color = c;
            }
        }
        return Arrays.copyOf(out, n);
    }

    private static int color(int[] art, int x, int y, boolean outline) {
        int own = pixel(art, x, y);
        if (own != 0 || !outline) return own;
        int alpha = 0;
        for (int dy = -1; dy <= 1; dy++) for (int dx = -1; dx <= 1; dx++) alpha = Math.max(alpha, pixel(art, x + dx, y + dy) >>> 24);
        return alpha * 3 / 4 << 24;
    }

    private static int pixel(int[] art, int x, int y) {
        return x < 0 || y < 0 || x >= N || y >= N ? 0 : art[at(x, y)];
    }
}
