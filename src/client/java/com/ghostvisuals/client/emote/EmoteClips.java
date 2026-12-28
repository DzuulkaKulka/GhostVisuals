package com.ghostvisuals.client.emote;

import static com.ghostvisuals.client.emote.EmoteRig.*;

/** The dances. Numbers are skin pixels and degrees, see {@link EmoteRig}. */
public final class EmoteClips {

    private EmoteClips() {}

    private static final float PI = (float) Math.PI;

    private static float sin(float x) {
        return (float) Math.sin(x);
    }

    /** Down on the beat, up between. */
    private static EmoteClip.Groove bounce(float depth, float perBeat) {
        return (p, b) -> p[HIP + 1] -= depth * (.5f + .5f * (float) Math.cos(b * perBeat * 2 * PI));
    }

    public static final EmoteClip[] ALL = {
            new EmoteClip("Griddy", 184, 16)
                    // heels tap in front while the arms swing together, then the goggles
                    .key(0, "hip 0 -1.2 0; turn 4 8 0; chest 10 0 0; head -6 0 0; hands 5.2 3 6.5; elbows .4 -.2 -1; lf 2.2 1.6 6.8; rf 2 0 -1")
                    .key(1, "hip 0 .2 0; turn 2 0 0; hands 6 1.4 -4.5; lf 2 2.5 0; rf 2 0 0")
                    .key(2, "hip 0 -1.2 0; turn 4 -8 0; hands 5.2 3 6.5; lf 2 0 -1; rf 2.2 1.6 6.8")
                    .key(3, "hip 0 .2 0; turn 2 0 0; hands 6 1.4 -4.5; lf 2 0 0; rf 2 2.5 0")
                    .key(4, "hip 0 -1.2 0; turn 4 8 0; hands 5.2 3 6.5; lf 2.2 1.6 6.8; rf 2 0 -1")
                    .key(5, "hip 0 .2 0; turn 2 0 0; hands 6 1.4 -4.5; lf 2 2.5 0; rf 2 0 0")
                    .key(6, "hip 0 -1.2 0; turn 4 -8 0; hands 5.2 3 6.5; lf 2 0 -1; rf 2.2 1.6 6.8")
                    .key(7, "hip 0 .2 0; turn 2 0 0; hands 6 1.4 -4.5; lf 2 0 0; rf 2 2.5 0")
                    .key(8, "hip 0 -1.2 0; turn 0 0 0; chest 4 0 0; hands 4.4 12 7; elbows 1 -.2 -.2; lf 2.2 1.6 6.8; rf 2 0 -1")
                    .key(9, "hip 0 .2 0; chest -6 0 -5; head -8 0 -8; hands 2.9 16.4 6.6; elbows 1 .15 0; lf 2 2.5 0; rf 2 0 0")
                    .key(10, "hip 0 -1.2 0; chest -4 0 -7; head -4 6 -10; lf 2 0 -1; rf 2.2 1.6 6.8")
                    .key(11, "hip 0 .2 0; chest -6 0 5; head -8 0 8; lf 2 0 0; rf 2 2.5 0")
                    .key(12, "hip 0 -1.2 0; chest -4 0 7; head -4 -6 10; lf 2.2 1.6 6.8; rf 2 0 -1")
                    .key(13, "hip 0 .2 0; chest -6 0 -5; head -8 0 -8; lf 2 2.5 0; rf 2 0 0")
                    .key(14, "hip 0 -1.2 0; chest 4 0 0; head -6 0 0; hands 5 9 7; elbows .8 -.2 -.6; lf 2 0 -1; rf 2.2 1.6 6.8")
                    .key(15, "hip 0 .2 0; turn 2 0 0; chest 10 0 0; hands 6 1.4 -4.5; elbows .4 -.2 -1; lf 2 0 0; rf 2 2.5 0"),

            new EmoteClip("Floss", 236, 4)
                    // both arms to one side, the hips to the other; one arm passes in front, the next time behind
                    .key(0, "hip -2.6 -1 0; turn 0 0 5; chest 3 6 -9; head 0 -4 4; lh 11.5 3.6 -2.2; rh -5 1.4 5; elbows .3 0 -1; feet 3.2 0 0")
                    .key(1, "hip 2.6 -1 0; turn 0 0 -5; chest 3 6 9; head 0 -4 -4; rh 11.5 3.6 2.4; lh -2.4 1.6 -4.4")
                    .key(2, "hip -2.6 -1 0; turn 0 0 5; chest 3 -6 -9; head 0 4 4; lh 11.5 3.6 2.4; rh -2.4 1.6 -4.4")
                    .key(3, "hip 2.6 -1 0; turn 0 0 -5; chest 3 -6 9; head 0 4 -4; rh 11.5 3.6 -2.2; lh -5 1.4 5"),

            new EmoteClip("Take the L", 150, 4)
                    // the L stays on the forehead, the legs kick out to the sides
                    .key(0, "hip 1.6 0 0; air .6; turn 0 0 -6; chest 2 0 -4; head -4 0 8; rh .4 18.4 6.6; re 1 .1 -.1; lh 7.5 3 3; le 1 -.2 -.6; lf 2 0 0; rf 10.5 4.6 0")
                    .key(.5f, "hip .4 0 0; air 2.6; turn 0 0 0; chest 2 0 0; head -4 0 0; lh 6.6 1.6 0; lf 2.4 .8 0; rf 5 2 0")
                    .key(1, "hip -1.6 0 0; air .6; turn 0 0 6; chest 2 0 4; head -4 0 -8; lh 10 4.6 -1; lf 10.5 4.6 0; rf 2 0 0")
                    .key(1.5f, "hip -.4 0 0; air 2.6; turn 0 0 0; chest 2 0 0; head -4 0 0; lh 6.6 1.6 0; lf 5 2 0; rf 2.4 .8 0")
                    .key(2, "hip 1.6 0 0; air .6; turn 0 0 -6; chest 2 0 -4; head -4 0 8; lh 7.5 3 3; lf 2 0 0; rf 10.5 4.6 0")
                    .key(2.5f, "hip .4 0 0; air 2.6; turn 0 0 0; chest 2 0 0; head -4 0 0; lh 6.6 1.6 0; lf 2.4 .8 0; rf 5 2 0")
                    .key(3, "hip -1.6 0 0; air .6; turn 0 0 6; chest 2 0 4; head -4 0 -8; lh 10 4.6 -1; lf 10.5 4.6 0; rf 2 0 0")
                    .key(3.5f, "hip -.4 0 0; air 2.6; turn 0 0 0; chest 2 0 0; head -4 0 0; lh 6.6 1.6 0; lf 5 2 0; rf 2.4 .8 0"),

            new EmoteClip("Dab", 116, 8)
                    // wind up, hit, hold, and the other side
                    .key(0, "hip 0 -.8 0; hands 5.4 5 5; elbows .8 -.3 -.6; feet 3.6 0 0")
                    .key(.6f, "hip .8 -2.4 0; chest 12 14 -6; head 4 0 0; lh 3 8 6; rh 6.4 6 5")
                    .key(1, "hip -1.4 -1.8 1; turn 0 -8 0; chest 10 -14 15; head 28 -34 12; rh -4.6 16 5.4; re .9 .5 1; lh 13 14.4 0; le 0 -.3 -1; lf 4.6 0 -1; rf 3.4 0 1")
                    .key(1.25f, "hip -1.6 -2.2 1; chest 12 -16 17; head 32 -36 13")
                    .key(2.7f, "hip -1.5 -2 1; chest 11 -15 16; head 30 -35 12")
                    .key(3.4f, "hip 0 0 0; turn 0 0 0; chest 0 0 0; head 0 0 0; hands 6 3 3.4; elbows .8 -.3 -.6; feet 3.6 0 0")
                    .mirrored(),

            new EmoteClip("Wave", 100, 4)
                    // from the elbow, with the weight on one leg
                    .key(0, "hip -.9 -.5 0; turn 0 6 2; chest 0 0 -5; head -4 4 -7; rh 6.6 18.4 1.6; re 1 -.5 -.1; lh 4.9 1.2 1.6; le 1 .1 -.7; lf 3.4 0 .8; rf 2 0 0")
                    .key(.5f, "rh 11.4 16 1.6; chest 0 0 -3; head -4 4 -4")
                    .key(1, "rh 6.6 18.4 1.6; chest 0 0 -6; head -4 4 -8")
                    .key(1.5f, "rh 11.4 16 1.6; chest 0 0 -3; head -4 4 -4")
                    .key(2, "rh 6.6 18.4 1.6; chest 0 0 -5; head -4 -4 -7")
                    .key(2.5f, "rh 11.4 16 1.6; chest 0 0 -3; head -4 -4 -4")
                    .key(3, "rh 6.6 18.4 1.6; chest 0 0 -6; head -4 -2 -8")
                    .key(3.5f, "rh 11.4 16 1.6; chest 0 0 -3; head -4 0 -4")
                    .groove((p, b) -> p[HIP + 1] += .35f * sin(b * PI)),

            new EmoteClip("Zen", 60, 5)
                    // legs crossed, in the air, breathing
                    .key(0, "air 5; rel 1; hip 0 -5 0; chest 3 0 0; head 6 0 0; hands 7.4 1.6 5.4; elbows .8 -.6 -.5; lf -2.4 9.4 3.4; rf -2 9.8 7; knees 1 -.1 .25")
                    .key(2.5f, "air 7.4; chest -3 0 0; head -3 0 0; hands 7.6 1.8 5.2")
                    .groove((p, b) -> {
                        p[TURN + 1] += 5 * sin(b * PI * .2f);
                        p[TURN + 2] += 1.6f * sin(b * PI * .4f + 1);
                    }),

            new EmoteClip("Helicopter", 92, 4)
                    // the arms are the rotor
                    .key(0, "air 5; rel 1; turn 6 0 4; chest 0 0 0; head -10 0 0; lh 13.6 11 1.6; rh 13.6 9 -1.6; elbows 0 -1 -.2; lf 2.4 .8 -2; rf 2.6 1.6 1.4")
                    .key(1, "air 7; turn 4 360 -4; lh 13.6 9 1.6; rh 13.6 11 -1.6; lf 2.8 1.4 1.4; rf 2.2 .6 -2")
                    .key(2, "air 5.6; turn 6 720 4; lh 13.6 11 1.6; rh 13.6 9 -1.6; lf 2.4 .8 -2; rf 2.6 1.6 1.4")
                    .key(3, "air 7.4; turn 4 1080 -4; lh 13.6 9 1.6; rh 13.6 11 -1.6; lf 2.8 1.4 1.4; rf 2.2 .6 -2")
                    .key(4, "turn 6 1440 4"),

            new EmoteClip("Cheer", 132, 4)
                    // knees, jump, arms up; every second jump opens the legs
                    .key(0, "hip 0 -3.4 0; chest 16 0 0; head -10 0 0; hands 7 5 5; elbows .8 -.4 -.6; feet 3 0 0")
                    .key(.45f, "hip 0 0 0; air 1.4; chest -6 0 0; head -16 0 0; hands 7.4 17.6 1.6; elbows 1 0 .1; feet 2.4 0 0")
                    .key(1, "air 6.4; chest -10 0 0; head -14 0 0; hands 8.6 18.2 0; lf 2.6 1.6 -2; rf 2.6 1.6 -2")
                    .key(1.55f, "air 1.2; chest 0 0 0; feet 2.6 0 0; hands 8.6 16 3")
                    .key(2, "air 0; hip 0 -3.4 0; chest 16 0 0; head -10 0 0; hands 7 5 5; elbows .8 -.4 -.6; feet 3 0 0")
                    .key(2.45f, "hip 0 0 0; air 1.4; chest -6 0 0; head -16 0 0; hands 7.4 17.6 1.6; elbows 1 0 .1")
                    .key(3, "air 7; chest -8 0 0; hands 11 16.6 0; feet 8.4 3.4 0; knees .6 0 1")
                    .key(3.55f, "air 1.2; chest 0 0 0; feet 3 0 0; hands 8.6 16 3; knees .22 0 1"),

            new EmoteClip("Backflip", 120, 6)
                    // swing, jump, tuck, land
                    .key(0, "hip 0 -.3 0; hands 6.4 1.5 1.2; feet 2.4 0 0")
                    .key(.8f, "hip 0 -.4 0; chest 0 0 0; head -6 0 0; hands 6 13 8; elbows .4 -1 0; turn 0 0 0")
                    .key(1.5f, "hip 0 -5 -1.4; chest 30 0 0; head -22 0 0; hands 6.4 3 -5.6; elbows .3 0 -1; turn 6 0 0")
                    .key(2, "hip 0 0 0; air 3; rel .4; chest -8 0 0; head -18 0 0; hands 5.8 18.4 2; elbows 1 0 .2; turn -24 0 0; feet 2.4 0 0")
                    .key(2.5f, "air 14; rel 1; chest 24 0 0; head 18 0 0; hands 5.4 3.6 6.4; elbows 1 -.2 0; turn -150 0 0; feet 2.6 6 4.6")
                    .key(2.85f, "air 14.6; turn -245 0 0")
                    .key(3.3f, "air 5; rel .3; chest 14 0 0; head -8 0 0; hands 8 9 6; elbows .8 -.4 -.6; turn -350 0 0; feet 3 0 1")
                    .key(3.6f, "air 0; rel 0; hip 0 -5.4 -1; chest 34 0 0; head -24 0 0; hands 9.6 6 5.4; turn -358 0 0; feet 3 0 0")
                    .key(4.4f, "hip 0 0 0; chest -4 0 0; head -6 0 0; hands 8.6 17.4 1; elbows 1 0 0; turn -360 0 0")
                    .key(5.2f, "hip 0 -.4 0; chest -2 0 0; hands 9 17 1")
                    .key(6, "turn -360 0 0"),

            new EmoteClip("Moonwalk", 104, 4)
                    // one flat foot glides back while the other stands on its toes; a hand holds the brim
                    .key(0, "hip 0 -1.2 0; turn 0 0 0; chest 9 6 0; head 12 -6 0; rh 1.6 18.8 6.8; re 1 -.1 .1; lh 6.6 2 -3.4; lf 1.9 0 6; rf 1.9 1.5 -4.6")
                    .key(1, "hip 0 -1.6 0; chest 12 0 0; lh 6.4 1.4 1.6; lf 1.9 0 .4; rf 1.9 1.7 .6")
                    .key(1.9f, "hip 0 -1.2 0; chest 9 -6 0; head 12 6 0; lh 6 2.4 5; lf 1.9 .3 -4.6; rf 1.9 .6 6")
                    .key(2, "lf 1.9 1.5 -4.6; rf 1.9 0 6")
                    .key(3, "hip 0 -1.6 0; chest 12 0 0; lh 6.4 1.4 1.6; lf 1.9 1.7 .6; rf 1.9 0 .4")
                    .key(3.9f, "hip 0 -1.2 0; chest 9 6 0; head 12 -6 0; lh 6.6 2 -3.4; lf 1.9 .6 6; rf 1.9 .3 -4.6"),

            new EmoteClip("Robot", 112, 8)
                    // every move snaps into place and stops
                    .key(0, "lh 5.4 6.2 5.6; le .2 -1 -.6; rh 6.2 1.6 0; re .3 0 -1; chest 0 0 0; head 0 0 0; feet 2.4 0 0")
                    .key(.8f, "head 0 0 0")
                    .key(1, "chest 0 32 0; head 0 8 0; lh 6 14 4.6; le 1 -.2 -.2; rh 6 6 5.4; re .2 -1 -.6")
                    .key(1.8f, "chest 0 32 0; head 0 8 0")
                    .key(2, "chest 0 32 9; head 0 -40 0; hip 0 -1.4 0; lh 13 10 0; le 0 -1 0; rh 6 6 5.4")
                    .key(2.8f, "head 0 -40 0")
                    .key(3, "chest 0 0 0; head 0 0 14; hip 0 0 0; lh 9 5.4 0; le .5 1 0; rh 9 14.6 0; re .5 -1 0; lf 2.4 3 2; rf 2.4 0 0")
                    .key(3.8f, "head 0 0 14; lf 2.4 3 2")
                    .mirrored(),

            new EmoteClip("Headspin", 96, 4)
                    // upside down, the legs keep the spin going
                    .key(0, "hip 0 8 0; rel 1; turn 180 0 4; hands 7.6 18.2 3.4; elbows 1 -.3 .2; head 0 0 0; lf 9.4 3.4 1; rf 9.4 3.4 -1; knees .3 0 1")
                    .key(1, "turn 180 400 -4; lf 7 4.6 6; rf 7 4.6 -6")
                    .key(2, "turn 180 800 4; lf 4.4 6.4 3.4; rf 4.4 6.4 3.4")
                    .key(3, "turn 180 1120 -4; lf 8.6 3.6 -4.4; rf 8.6 3.6 4.4")
                    .key(4, "turn 180 1440 4"),

            new EmoteClip("Push-ups", 78, 2)
                    .key(0, "hip 0 -6.4 -2; rel 1; turn 70 0 0; hands 6.6 7 8.1; elbows .8 -1 .2; head -46 0 0; feet 2 0 0; chest 0 0 0")
                    .key(.9f, "hip 0 -9 -2; turn 82 0 0; hands 8 9.2 3.9; elbows 1 -.8 -.4; head -38 0 0")
                    .key(1.15f, "hip 0 -9 -2; turn 82 0 0; hands 8 9.2 3.9; elbows 1 -.8 -.4; head -40 0 0"),

            new EmoteClip("Laugh", 132, 8)
                    // holds the belly and slaps the knee, then throws the head back
                    .key(0, "hip 0 -2 -1; chest 30 -6 0; head 10 0 6; lh -.6 5 5; le 1 -.3 -.2; rh 5 1.4 8; re .8 0 -.6; feet 3.4 0 0")
                    .key(.5f, "rh 4.6 -1.4 5.4")
                    .key(1, "chest 34 -6 0; rh 5 2.4 8")
                    .key(1.5f, "rh 4.6 -1.4 5.4")
                    .key(2, "chest 30 -6 0; rh 5 1.8 8")
                    .key(2.5f, "rh 4.6 -1.4 5.4")
                    .key(3.4f, "hip 0 -1.6 1.4; chest -16 6 0; head -26 0 -6; rh -.2 4 5; re 1 -.3 -.2")
                    .key(5.6f, "hip 0 -1.2 1.4; chest -20 6 0; head -30 0 6")
                    .key(6.6f, "hip 0 -1.6 0; chest 10 0 0; head 0 0 0; rh 4 4 6")
                    .groove((p, b) -> {
                        p[CHEST] += 3 * sin(b * 4 * PI);
                        p[HIP + 1] += .4f * sin(b * 4 * PI);
                        p[HEAD] += 4 * sin(b * 4 * PI + 1);
                    }),

            new EmoteClip("Clap", 120, 4)
                    // claps in front, sways, and one over the head
                    .key(0, "hip 1.2 -.8 0; turn 0 6 -2; chest 4 0 4; head 2 0 5; hands 2.1 9.4 7.2; elbows 1 -.8 -.2; lf 3.4 0 0; rf 3.4 0 0")
                    .key(.5f, "hip 0 -.1 0; hands 5.4 9.8 6.4")
                    .key(1, "hip -1.2 -.8 0; turn 0 -6 2; chest 4 0 -4; head 2 0 -5; hands 2.1 9.4 7.2")
                    .key(1.5f, "hip 0 -.1 0; hands 5.4 9.8 6.4")
                    .key(2, "hip 1.2 -.8 0; turn 0 6 -2; chest 4 0 4; head 2 0 5; hands 2.1 9.4 7.2")
                    .key(2.5f, "hip 0 0 0; turn 0 0 0; chest -6 0 0; head -8 0 0; hands 8.6 15.4 3; elbows 1 0 0")
                    .key(3, "hip 0 -.6 0; chest -6 0 0; head -10 0 0; hands 2.2 19.6 2.6")
                    .key(3.5f, "hip 0 0 0; chest 2 0 0; head 0 0 0; hands 7 12 5.6; elbows 1 -.6 -.2"),

            new EmoteClip("Shuffle", 250, 4)
                    // running on the spot: one foot slides back while the other knee comes up
                    .key(0, "hip 0 -2 .6; turn 5 6 0; chest 8 -12 0; head -8 6 0; lf 2 0 5.4; rf 2 .4 -5.4; lh 5.6 4.6 -4.4; rh 5 8.4 6; elbows .5 -.6 -1")
                    .key(1, "hip 0 -.4 0; chest 6 4 0; head -8 0 0; lf 2 0 0; rf 2 6.4 3.6; lh 5.2 6 4; rh 5.4 5 -1")
                    .mirrored(),
    };
}
