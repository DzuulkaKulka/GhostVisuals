package com.ghostvisuals.client.cosmetics;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import org.joml.Matrix4f;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * The shapes of the things on the back and how they are put together. Space is the torso's own, in pixels of the skin:
 * y goes down from the neck, the back is at +z. Made by back/make.py. Knows nothing about the game, so it can be drawn without it.
 */
final class BackShape {
    /** Takes a part: eight numbers for a corner (place, picture, normal). A mirrored one has its corners the other way round. */
    interface Sink {
        void part(float[] corners, Matrix4f at, boolean mirrored);
    }

    private static final float RAD = (float) Math.PI / 180f;

    private final Map<String, float[]> parts = new HashMap<>();

    BackShape(InputStream in) throws IOException {
        // plain text: for every part a list of corners, one on a line
        try (Reader text = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            for (var part : JsonParser.parseReader(text).getAsJsonObject().entrySet()) {
                JsonArray numbers = part.getValue().getAsJsonArray();
                float[] corners = new float[numbers.size()];
                for (int i = 0; i < corners.length; i++) corners[i] = numbers.get(i).getAsFloat();
                parts.put(part.getKey(), corners);
            }
        }
    }

    void part(Sink sink, String name, Matrix4f at) {
        sink.part(parts.get(name), at, false);
    }

    // ── wings ─────────────────────────────────────────────────────────

    /** Angles of the three bones above the horizon, folded and spread. */
    private static final float[] FOLDED = {62, -48, -82}, SPREAD = {54, 34, 4};
    private static final float[] BONES = {7.4f, 7.8f, 6f};
    /** Every feather: bone, place along it, length, angle from straight down when folded and when spread. */
    private static final float[][] FLIGHT = {
            {0, .10f, 8, -4, -8}, {0, .38f, 10, -3, -1}, {0, .66f, 12, -2, 6}, {0, .94f, 13, -1, 12},
            {1, .22f, 14, 0, 18}, {1, .46f, 14, 1, 24}, {1, .70f, 15, 2, 30}, {1, .94f, 16, 3, 37},
            {2, .18f, 16, 3, 46}, {2, .40f, 16, 4, 56}, {2, .62f, 16, 5, 67}, {2, .82f, 15, 6, 79}, {2, 1.0f, 13, 7, 92}};
    private static final float[][] COVER = {
            {0, .06f, 5, -4, -10}, {0, .34f, 5, -3, -4}, {0, .62f, 6, -2, 2}, {0, .92f, 6, -1, 8},
            {1, .20f, 7, 0, 13}, {1, .46f, 7, 1, 19}, {1, .72f, 7, 2, 26}, {1, .98f, 7, 3, 37},
            {2, .30f, 7, 4, 52}, {2, .60f, 6, 5, 68}, {2, .92f, 5, 6, 86}};
    private static final float[][] SHORT = {
            {0, .10f, 3, 0, -4}, {0, .42f, 3, 0, 2}, {0, .74f, 4, 0, 8}, {1, .06f, 4, 0, 14}, {1, .34f, 4, 0, 20}, {1, .62f, 4, 0, 27},
            {1, .90f, 4, 0, 36}, {2, .24f, 4, 0, 50}, {2, .58f, 3, 0, 68}, {2, .90f, 3, 0, 88}};

    /**
     * @param open 0 folded on the back, 1 spread wide
     * @param beat -1 pressed down, 1 lifted
     * @param lag  the same a moment ago: the tips come after the shoulders
     * @param out  how far the wings stand off the back, for armour
     */
    void wings(Sink sink, Matrix4f torso, float open, float beat, float lag, float out) {
        for (int side = -1; side <= 1; side += 2) {
            Matrix4f root = new Matrix4f(torso).translate(side * 1.4f, 3.2f, 2.9f + out).scale(side, 1, 1)
                    .rotateY(-(mix(10, 26, open) - 15 * beat * (.35f + .65f * open)) * RAD)
                    .rotateZ(-(beat * mix(4, 17, open) - (1 - open) * 2) * RAD)
                    .rotateX(mix(7, 3, open) * RAD);
            wing(sink, root, side < 0, open, beat - lag);
        }
    }

    private void wing(Sink sink, Matrix4f root, boolean mirrored, float open, float whip) {
        Matrix4f[] bones = new Matrix4f[3];
        float[] angle = new float[3];
        Matrix4f at = new Matrix4f(root);
        for (int i = 0; i < 3; i++) {
            angle[i] = mix(FOLDED[i], SPREAD[i], open) + whip * (i == 0 ? 0 : -9);
            if (i > 0) at.rotateY(whip * 11 * RAD);
            bones[i] = new Matrix4f(at);
            // the arm lies along +y of its shape
            Matrix4f arm = new Matrix4f(at).rotateZ((-90 - angle[i]) * RAD).scale(i == 2 ? .72f : i == 1 ? .86f : 1, BONES[i] / 7.4f, i == 2 ? .7f : .9f);
            sink.part(parts.get("arm"), arm, mirrored);
            at.translate((float) Math.cos(angle[i] * RAD) * BONES[i], (float) -Math.sin(angle[i] * RAD) * BONES[i], 0);
        }
        feathers(sink, bones, angle, FLIGHT, "f", 0, mirrored, open, whip);
        for (int face = -1; face <= 1; face += 2) {
            feathers(sink, bones, angle, COVER, "c", face * .78f, mirrored, open, whip);
            feathers(sink, bones, angle, SHORT, "c", face * 1.3f, mirrored, open, whip);
        }
    }

    private void feathers(Sink sink, Matrix4f[] bones, float[] angle, float[][] list, String kind, float z, boolean mirrored, float open, float whip) {
        for (int i = 0; i < list.length; i++) {
            float[] f = list[i];
            int b = (int) f[0];
            float along = f[1] * BONES[b], turn = mix(f[3], f[4], open) + whip * 5 * b;
            // neighbours lie on each other like tiles
            Matrix4f at = new Matrix4f(bones[b]).translate((float) Math.cos(angle[b] * RAD) * along,
                            (float) -Math.sin(angle[b] * RAD) * along - .6f, z + (i % 2 == 0 ? .11f : -.11f) + i * .012f)
                    .rotateZ(-turn * RAD);
            sink.part(parts.get(kind + (int) f[2]), at, mirrored);
        }
    }

    private static float mix(float a, float b, float t) {
        return a + (b - a) * t;
    }
}
