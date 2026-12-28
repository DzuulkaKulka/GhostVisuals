package com.ghostvisuals.client.emote;

import org.joml.Matrix3f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Turns the few numbers of a dance pose into the six parts of the player model. The hands and feet are told where to be
 * and the elbows and knees follow from that, so planted feet stay planted while the body moves.
 * <p>Space: one unit is a skin pixel, x to the player's left, y up, z to where the player looks, the ground at 0.
 * For the hands and feet x counts away from the middle of the body, so the same numbers fit both sides.
 */
public final class EmoteRig {

    /** Where the values of a pose sit in its array; each takes three numbers, unless noted. */
    public static final int HIP = 0, TURN = 3, CHEST = 6, HEAD = 9, LH = 12, RH = 15, LF = 18, RF = 21,
            LE = 24, RE = 27, LK = 30, RK = 33, AIR = 36, REL = 37, SIZE = 38;
    public static final int P_HEAD = 0, P_BODY = 1, P_RIGHT_ARM = 2, P_LEFT_ARM = 3, P_RIGHT_LEG = 4, P_LEFT_LEG = 5;

    /** How far below its own pivot a limb bends, in pixels. */
    public static final float ELBOW = 4f, KNEE = 6f;
    private static final float HAND = 5f, SHIN = 6f, SOFT = 2.4f, RAD = (float) Math.PI / 180f;

    /** The hips: where they are and how they are turned. */
    public final Vector3f pelvis = new Vector3f();
    public final Quaternionf turn = new Quaternionf();
    /** The parts as the game's model wants them: positions with y down, rotations in the same space. */
    public final Vector3f[] pos = new Vector3f[6];
    public final Quaternionf[] rot = new Quaternionf[6];
    /** Elbows forward are positive, knees backward negative. */
    public final float[] bend = new float[6];

    private final Quaternionf chest = new Quaternionf(), q = new Quaternionf();
    private final Vector3f a = new Vector3f(), b = new Vector3f(), c = new Vector3f(), x = new Vector3f(), y = new Vector3f(), z = new Vector3f();
    private final Matrix3f m = new Matrix3f();

    public EmoteRig() {
        for (int i = 0; i < 6; i++) {
            pos[i] = new Vector3f();
            rot[i] = new Quaternionf();
        }
    }

    /** A relaxed stand. */
    public static float[] rest() {
        float[] p = new float[SIZE];
        for (int side = 0; side < 2; side++) {
            put(p, LH + side * 3, 6.4f, 1.3f, 1.2f);
            put(p, LF + side * 3, 2.2f, 0, 0);
            put(p, LE + side * 3, .5f, -.4f, -1f);
            put(p, LK + side * 3, .22f, 0, 1f);
        }
        return p;
    }

    static void put(float[] p, int at, float x, float y, float z) {
        p[at] = x;
        p[at + 1] = y;
        p[at + 2] = z;
    }

    private static void euler(Quaternionf q, float[] p, int at) {
        q.rotationYXZ(p[at + 1] * RAD, p[at] * RAD, p[at + 2] * RAD);
    }

    public void solve(float[] p) {
        euler(turn, p, TURN);
        euler(chest, p, CHEST);
        pelvis.set(p[HIP], 12 + p[HIP + 1] + p[AIR], p[HIP + 2]);
        // a leg does not stretch: hips that are too high for the feet on the ground come down
        float rel = Math.clamp(p[REL], 0f, 1f);
        if (rel < 1) {
            float top = pelvis.y;
            for (int side = 0; side < 2; side++) {
                foot(p, side, rel, a);
                turn.transform(b.set(side == 0 ? 1.9f : -1.9f, 0, 0));
                float dx = a.x - b.x - pelvis.x, dz = a.z - b.z - pelvis.z;
                float reach = a.y + (float) Math.sqrt(Math.max(9, 11.9f * 11.9f - dx * dx - dz * dz)) - b.y;
                float hold = (1 - rel) * Math.clamp(1.6f - p[LF + side * 3 + 1] * .5f, 0f, 1f);
                top = Math.min(top, pelvis.y + (Math.min(pelvis.y, reach) - pelvis.y) * hold);
            }
            pelvis.y = top;
        }
        part(P_BODY, chest.transform(a.set(0, 12, 0)), chest, 0);
        part(P_HEAD, a, q.set(chest).mul(head(p)), 0);
        for (int side = 0; side < 2; side++) {
            float s = side == 0 ? 1 : -1;
            // the arm, in the space of the chest
            a.set(5 * s, 10, 0);
            b.set(p[LH + side * 3] * s, p[LH + side * 3 + 1], p[LH + side * 3 + 2]);
            c.set(p[LE + side * 3] * s, p[LE + side * 3 + 1], p[LE + side * 3 + 2]);
            float bent = reach(a, b, c, ELBOW, HAND, -1);
            chest.transform(a);
            part(side == 0 ? P_LEFT_ARM : P_RIGHT_ARM, a, q.premul(chest), bent);
            // the leg, in the space of the hips
            foot(p, side, rel, b);
            turn.transformInverse(b.sub(pelvis));
            a.set(1.9f * s, 0, 0);
            c.set(p[LK + side * 3] * s, p[LK + side * 3 + 1], p[LK + side * 3 + 2]);
            bent = reach(a, b, c, KNEE, SHIN, 1);
            part(side == 0 ? P_LEFT_LEG : P_RIGHT_LEG, a, q, -bent);
        }
    }

    private final Quaternionf nod = new Quaternionf();

    private Quaternionf head(float[] p) {
        euler(nod, p, HEAD);
        return nod;
    }

    /** The sole of a foot: on the ground, or carried along with the hips. */
    private void foot(float[] p, int side, float rel, Vector3f out) {
        float s = side == 0 ? 1 : -1;
        int at = LF + side * 3;
        out.set(p[at] * s, p[at + 1] + p[AIR], p[at + 2]);
        if (rel > 0) {
            turn.transform(z.set(p[at] * s, p[at + 1] - 12, p[at + 2])).add(pelvis);
            out.lerp(z, rel);
        }
    }

    /** Two bones from a to b, the joint pushed towards the pole; leaves the turn of the first bone in {@code q}. */
    private float reach(Vector3f from, Vector3f to, Vector3f pole, float upper, float lower, int side) {
        x.set(to).sub(from);
        float d = x.length();
        if (d < .01f) x.set(0, -1, 0);
        else x.div(d);
        d = Math.clamp(d, Math.abs(upper - lower) + 1.6f, (upper + lower) * .998f);
        // the pole, straightened against the way to the target
        y.set(x).mul(-pole.dot(x)).add(pole);
        if (y.lengthSquared() < 1e-5f) y.set(0, x.z, -x.y).add(0, 0, 1e-3f);
        y.normalize();
        float cos = Math.clamp((upper * upper + d * d - lower * lower) / (2 * upper * d), -1f, 1f);
        float sin = (float) Math.sqrt(1 - cos * cos);
        float inner = Math.clamp((upper * upper + lower * lower - d * d) / (2 * upper * lower), -1f, 1f);
        // down the first bone, and the side the joint sticks out to
        z.set(y).mul(cos).sub(x.x * sin, x.y * sin, x.z * sin).mul(side);
        y.mul(sin).add(x.x * cos, x.y * cos, x.z * cos).negate();
        y.cross(z, x);
        q.setFromNormalized(m.set(x, y, z));
        return (float) (Math.PI - Math.acos(inner));
    }

    private void part(int i, Vector3f at, Quaternionf r, float bent) {
        pos[i].set(at.x, 12 - at.y, -at.z);
        rot[i].set(r.x, -r.y, -r.z, r.w);
        bend[i] = bent;
    }

    /**
     * Bends a point of a limb around its joint. {@code v} is in the limb's own space with y down; the part above the joint
     * stays, the part below swings, and a short stretch in between makes the curve. {@code n} is a normal that turns along.
     */
    public static void bend(Vector3f v, Vector3f n, float joint, float angle) {
        float to = Math.abs(angle);
        if (to < .01f || v.y <= joint - SOFT) return;
        float dir = angle < 0 ? 1 : -1;
        float tan = (float) Math.tan(Math.min(to, 2.9f) / 2), radius = SOFT / tan;
        float along = v.y - joint, phi = to * Math.clamp((along + SOFT) / (2 * SOFT), 0f, 1f);
        float sin = (float) Math.sin(phi), cos = (float) Math.cos(phi);
        float cy = joint - SOFT + radius * sin, cz = radius * (1 - cos), depth = v.z * dir;
        // inside the elbow there is no room for the whole thickness
        float over = Math.max(0, along - SOFT);
        v.y = cy + over * cos - depth * sin;
        v.z = (cz + over * sin + depth * cos) * dir;
        float ny = n.y, nz = n.z * dir;
        n.y = ny * cos - nz * sin;
        n.z = (ny * sin + nz * cos) * dir;
    }

    /** The cuts a side of a limb needs to look round when bent. */
    public static float[] cuts(float joint) {
        float[] cuts = new float[7];
        for (int i = 0; i < 7; i++) cuts[i] = joint - SOFT + 2 * SOFT * i / 6f;
        return cuts;
    }
}
