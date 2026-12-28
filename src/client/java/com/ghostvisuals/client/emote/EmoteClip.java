package com.ghostvisuals.client.emote;

import java.util.ArrayList;
import java.util.List;

/** One dance: a few key poses written as text, played in a loop with smooth curves between them. */
public final class EmoteClip {

    /** Something that keeps going under the key poses, such as breathing or a bounce. */
    public interface Groove {
        void add(float[] pose, float beat);
    }

    public final String name;
    private final float perSecond;
    private final float length;
    private final List<float[]> poses = new ArrayList<>();
    private final List<Float> times = new ArrayList<>();
    private float[] end;
    private Groove groove = (p, b) -> { };
    private float[][] slopes;

    /** {@code beats} long, at {@code bpm} beats a minute. */
    public EmoteClip(String name, float bpm, float beats) {
        this.name = name;
        this.perSecond = bpm / 60f;
        this.length = beats;
    }

    /** A key pose; what it does not mention stays as in the one before. At the very end only turns count: the loop goes on from there. */
    public EmoteClip key(float beat, String text) {
        float[] p = poses.isEmpty() ? EmoteRig.rest() : poses.getLast().clone();
        for (String part : text.split(";")) {
            String[] w = part.trim().split("\\s+");
            if (w[0].isEmpty()) continue;
            int[] at = switch (w[0]) {
                case "hip" -> new int[]{EmoteRig.HIP};
                case "turn" -> new int[]{EmoteRig.TURN};
                case "chest" -> new int[]{EmoteRig.CHEST};
                case "head" -> new int[]{EmoteRig.HEAD};
                case "lh" -> new int[]{EmoteRig.LH};
                case "rh" -> new int[]{EmoteRig.RH};
                case "hands" -> new int[]{EmoteRig.LH, EmoteRig.RH};
                case "lf" -> new int[]{EmoteRig.LF};
                case "rf" -> new int[]{EmoteRig.RF};
                case "feet" -> new int[]{EmoteRig.LF, EmoteRig.RF};
                case "le" -> new int[]{EmoteRig.LE};
                case "re" -> new int[]{EmoteRig.RE};
                case "elbows" -> new int[]{EmoteRig.LE, EmoteRig.RE};
                case "lk" -> new int[]{EmoteRig.LK};
                case "rk" -> new int[]{EmoteRig.RK};
                case "knees" -> new int[]{EmoteRig.LK, EmoteRig.RK};
                case "air" -> new int[]{EmoteRig.AIR};
                case "rel" -> new int[]{EmoteRig.REL};
                default -> throw new IllegalArgumentException(name + ": " + w[0]);
            };
            for (int i : at) for (int k = 1; k < w.length; k++) p[i + k - 1] = Float.parseFloat(w[k]);
        }
        if (beat >= length) {
            end = p;
            return this;
        }
        poses.add(p);
        times.add(beat);
        return this;
    }

    /** The second half is the first one seen in a mirror. */
    public EmoteClip mirrored() {
        int n = poses.size();
        for (int i = 0; i < n; i++) {
            poses.add(mirror(poses.get(i)));
            times.add(times.get(i) + length / 2);
        }
        return this;
    }

    private static float[] mirror(float[] p) {
        float[] m = p.clone();
        m[EmoteRig.HIP] = -p[EmoteRig.HIP];
        for (int at : new int[]{EmoteRig.TURN, EmoteRig.CHEST, EmoteRig.HEAD}) {
            m[at + 1] = -p[at + 1];
            m[at + 2] = -p[at + 2];
        }
        for (int at : new int[]{EmoteRig.LH, EmoteRig.LF, EmoteRig.LE, EmoteRig.LK}) {
            System.arraycopy(p, at, m, at + 3, 3);
            System.arraycopy(p, at + 3, m, at, 3);
        }
        return m;
    }

    public EmoteClip groove(Groove groove) {
        this.groove = groove;
        return this;
    }

    private float lap(int channel) {
        return end == null || channel < EmoteRig.TURN || channel > EmoteRig.TURN + 2 ? 0 : end[channel] - poses.getFirst()[channel];
    }

    /** Slopes that never shoot past a key, so a held pose really holds. */
    private float[][] slopes() {
        int n = poses.size();
        float[][] all = new float[n][EmoteRig.SIZE];
        for (int c = 0; c < EmoteRig.SIZE; c++) {
            for (int i = 0; i < n; i++) {
                int before = (i + n - 1) % n, after = (i + 1) % n;
                float hb = times.get(i) - times.get(before) + (i == 0 ? length : 0), ha = times.get(after) - times.get(i) + (i == n - 1 ? length : 0);
                float db = (poses.get(i)[c] - poses.get(before)[c] + (i == 0 ? lap(c) : 0)) / hb;
                float da = (poses.get(after)[c] - poses.get(i)[c] + (i == n - 1 ? lap(c) : 0)) / ha;
                all[i][c] = da * db <= 0 ? 0 : 3 * (hb + ha) / ((2 * ha + hb) / db + (ha + 2 * hb) / da);
            }
        }
        return all;
    }

    public float[] at(float seconds) {
        if (slopes == null) slopes = slopes();
        float beat = seconds * perSecond, t = beat - (float) Math.floor(beat / length) * length;
        int n = poses.size(), i = n - 1;
        while (i > 0 && times.get(i) > t) i--;
        int next = (i + 1) % n;
        float h = times.get(next) - times.get(i) + (i == n - 1 ? length : 0), u = (t - times.get(i)) / h;
        float u2 = u * u, u3 = u2 * u;
        float[] from = poses.get(i), to = poses.get(next), out = new float[EmoteRig.SIZE];
        for (int c = 0; c < out.length; c++) {
            float target = to[c] + (i == n - 1 ? lap(c) : 0);
            out[c] = (2 * u3 - 3 * u2 + 1) * from[c] + (u3 - 2 * u2 + u) * h * slopes[i][c]
                    + (3 * u2 - 2 * u3) * target + (u3 - u2) * h * slopes[next][c];
        }
        groove.add(out, beat);
        return out;
    }

    public float seconds() {
        return length / perSecond;
    }
}
