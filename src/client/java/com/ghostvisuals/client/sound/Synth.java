package com.ghostvisuals.client.sound;

import org.lwjgl.BufferUtils;

import javax.sound.sampled.AudioFormat;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;

/** The built-in sounds, generated in code so the mod ships no audio files. */
public final class Synth {

    private static final int RATE = 44100;
    private static final AudioFormat FORMAT = new AudioFormat(RATE, 16, 1, true, false);
    private static final Map<String, Clip> CACHE = new HashMap<>();

    private interface Wave {
        double at(double t);
    }

    private Synth() {}

    public static synchronized Clip get(String name) {
        return CACHE.computeIfAbsent(name, Synth::make);
    }

    private static Clip make(String name) {
        Random random = new Random(11);
        return switch (name) {
            case "Bell" -> render(0.8, t -> Math.exp(-t * 6) * (0.55 * sin(1046, t) + 0.3 * sin(1046 * 2.76, t) * Math.exp(-t * 5)
                    + 0.15 * sin(1046 * 5.4, t) * Math.exp(-t * 12)));
            case "Bubble" -> render(0.16, t -> Math.sin(2 * Math.PI * (320 * t + 2600 * t * t)) * Math.sin(Math.PI * t / 0.16) * 0.8);
            case "Pop" -> render(0.09, t -> Math.sin(2 * Math.PI * (560 * t - 2200 * t * t)) * Math.exp(-t * 35) * 0.9);
            case "Click" -> render(0.04, t -> Math.exp(-t * 160) * (0.5 * sin(2400, t) + 0.4 * (random.nextDouble() * 2 - 1)));
            case "Coin" -> render(0.4, t -> (t < 0.07 ? soft(988, t) : soft(1319, t) * Math.exp(-(t - 0.07) * 9)) * 0.45);
            // three quick steps up and a held top note with its overtones
            case "Level up" -> render(0.85, t -> {
                double[] notes = {784, 988, 1175, 1568};
                double value = 0;
                for (int i = 0; i < notes.length; i++) {
                    double own = t - i * 0.075;
                    if (own > 0) value += (sin(notes[i], own) + 0.35 * sin(notes[i] * 2, own) * Math.exp(-own * 9)
                            + 0.12 * sin(notes[i] * 4, own) * Math.exp(-own * 20)) * Math.exp(-own * (i == 3 ? 5.5 : 13)) * Math.min(1, own * 300);
                }
                return value * 0.36;
            });
            default -> render(0.3, t -> Math.exp(-t * 16) * (0.7 * Math.sin(2 * Math.PI * (210 * t - 130 * t * t)) + 0.3 * sin(431, t))
                    + Math.exp(-t * 220) * 0.35 * (random.nextDouble() * 2 - 1)); // Wood
        };
    }

    private static double sin(double hz, double t) {
        return Math.sin(2 * Math.PI * hz * t);
    }

    private static double soft(double hz, double t) {
        return sin(hz, t) + sin(hz * 3, t) / 4;
    }

    private static Clip render(double seconds, Wave wave) {
        int count = (int) (seconds * RATE);
        ByteBuffer data = BufferUtils.createByteBuffer(count * 2).order(ByteOrder.LITTLE_ENDIAN);
        for (int i = 0; i < count; i++) {
            double t = i / (double) RATE;
            // a short fade at both ends keeps the clip from clicking
            double edge = Math.min(1, Math.min(i / 40.0, (count - i) / 300.0));
            data.putShort((short) (Math.max(-1, Math.min(1, wave.at(t) * edge)) * 30000));
        }
        data.flip();
        return new Clip(data, FORMAT);
    }
}
