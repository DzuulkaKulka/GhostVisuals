package com.ghostvisuals.client.module.modules.visuals;

import com.ghostvisuals.client.gui.Msdf;
import com.ghostvisuals.client.gui.Theme;
import com.ghostvisuals.client.hud.Lyrics;
import com.ghostvisuals.client.hud.MediaBridge;
import com.ghostvisuals.client.module.Category;
import com.ghostvisuals.client.module.Module;
import com.ghostvisuals.client.module.setting.ActionSetting;
import com.ghostvisuals.client.module.setting.BooleanSetting;
import com.ghostvisuals.client.module.setting.ModeSetting;
import com.ghostvisuals.client.module.setting.NumberSetting;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Lyrics hung in the air in front of the player: short phrases appear one by one in different places. */
public final class Lyrics3D extends Module {
    private final ActionSetting source = add(new ActionSetting("Song lyrics are off", "Turn on", () -> Theme.setLyrics(true))
            .showWhen(() -> !Theme.lyrics()));
    private final NumberSetting height = add(new NumberSetting("Height", 2, -20, 30, 1, "°"));
    private final NumberSetting distance = add(new NumberSetting("Distance", 5, 3, 25, .5f, " blocks"));
    private final NumberSetting size = add(new NumberSetting("Size", 100, 40, 200, 5, "%").asPercent(100f));
    private final NumberSetting spread = add(new NumberSetting("Spread", 100, 40, 160, 5, "%").asPercent(100f));
    private final NumberSetting fade = add(new NumberSetting("Transition", 600, 200, 1200, 20, " ms"));
    private final ModeSetting anim = add(new ModeSetting("Animation", new String[]{"Off", "Float", "Pop", "Float + Pop"}, 3));
    private final ModeSetting exit = add(new ModeSetting("Exit", new String[]{"Fade", "Letters fall"}, 1));
    private final NumberSetting motion = add(new NumberSetting("Motion", 100, 0, 200, 10, "%").asPercent(100f).showWhen(() -> anim.getIndex() != 0));
    private final BooleanSetting accentWords = add(new BooleanSetting("Accent words", true));

    private static final float[] SLOT_AZ = {-13f, 11f, -3f};
    private static final float[] SLOT_EL = {13f, 4f, -4f};
    private final BooleanSetting shine = add(new BooleanSetting("Word shine", true));
    private final NumberSetting offset = add(new NumberSetting("Sync offset", 400, -1500, 1500, 25, " ms"));
    private long lastElapsed;
    private String lastText = "";
    private final boolean[] placed = new boolean[3];
    private final float[] phYaw = new float[3], phPitch = new float[3];
    private final long[] placedAt = new long[3];

    public Lyrics3D() {
        super("Lyrics 3D", "Synced lyrics floating in front of you", Category.VISUALS);
        LevelRenderEvents.COLLECT_SUBMITS.register(this::render);
    }

    @Override public void onTick() {
        if (Theme.lyrics()) MediaBridge.get().start();
    }

    private static float wrap(float deg) {
        deg %= 360f;
        if (deg > 180f) deg -= 360f;
        if (deg < -180f) deg += 360f;
        return deg;
    }

    /** The player's accent colour; only very dark ones are lifted so they stay readable without an outline. */
    private static int accentInk() {
        int rgb = Theme.accent() & 0xffffff;
        float lum = (.2126f * (rgb >> 16 & 255) + .7152f * (rgb >> 8 & 255) + .0722f * (rgb & 255)) / 255f;
        return lum < .45f ? Theme.mix(rgb | 0xff000000, 0xffffffff, (.45f - lum) / (1f - lum)) & 0xffffff : rgb;
    }

    /** Which word of the line gets the accent colour; most lines get one, some stay fully white. */
    private static int accentWord(String line) {
        Random r = new Random(line.hashCode() * 131L + 5);
        if (r.nextFloat() > .65f) return -1;
        String[] words = line.trim().split("\\s+");
        List<Integer> long4 = new ArrayList<>();
        for (int i = 0; i < words.length; i++)
            if (words[i].codePoints().filter(Character::isLetter).count() >= 4) long4.add(i);
        return long4.isEmpty() ? -1 : long4.get(r.nextInt(long4.size()));
    }

    /** Split a line into at most three phrases of similar length. */
    private static List<String> phrases(String text) {
        String[] w = text.trim().split("\\s+");
        int n = Math.min(3, Math.max(1, (w.length + 2) / 3));
        if (w.length >= 5) n = Math.min(3, w.length / 2);
        List<String> out = new ArrayList<>();
        int at = 0;
        for (int i = 0; i < n; i++) {
            int take = (w.length - at + (n - i) - 1) / (n - i);
            out.add(String.join(" ", java.util.Arrays.copyOfRange(w, at, at + take)));
            at += take;
        }
        return out;
    }

    private void render(LevelRenderContext ctx) {
        if (!isEnabled() || !Theme.lyrics()) return;
        var media = MediaBridge.get();
        if (!media.hasSession() || !media.isPlaying()) return;
        var lyrics = Lyrics.get();
        lyrics.enabled = true;
        var verse = lyrics.verse(media.title(), media.artist(), media.position() + offset.get() / 1000f, media.duration());
        if (verse == null) return;
        Minecraft mc = Minecraft.getInstance();
        var cam = mc.gameRenderer.mainCamera();
        float yaw = cam.yRot(), pitch = cam.xRot();

        // Phrases hang in the world: each one is placed where the player looks when it appears and stays there.
        if (!verse.text().equals(lastText) || verse.elapsed() + 120 < lastElapsed) {
            java.util.Arrays.fill(placed, false);
            lastText = verse.text();
        }

        lastElapsed = verse.elapsed();

        // Live camera basis (no roll) so every phrase stays a straight horizontal line on screen.
        double yr = Math.toRadians(yaw), pr = Math.toRadians(pitch);
        float fx = (float)(-Math.sin(yr) * Math.cos(pr)), fy = (float)-Math.sin(pr), fz = (float)(Math.cos(yr) * Math.cos(pr));
        float rx = (float)-Math.cos(yr), ry = 0f, rz = (float)-Math.sin(yr);
        float ux = ry * fz - rz * fy, uy = rz * fx - rx * fz, uz = rx * fy - ry * fx;

        List<String> chunks = phrases(verse.text());
        long total = verse.elapsed() + verse.remaining();
        total = Math.max(1L, total);
        float fadeMs = Math.max(1f, fade.get());
        float spreadK = spread.get() / 100f;
        // Moving the text away shrinks the whole group, as with any object in the world; 5 blocks is the neutral distance.
        float blocks = distance.get(), near = 5f / blocks;
        float baseEm = .11f * size.get() / 100f;

        Random rnd = new Random(verse.text().hashCode() * 31L + 7);
        // Read from top to bottom, with small deterministic offsets.
        int accented = accentWords.get() ? accentWord(verse.text()) : -1;
        int accentRgb = accentInk();

        long[] starts = lyrics.wordStarts();
        int wordIdx = 0;
        for (int i = 0; i < chunks.size(); i++) {
            // A phrase appears when its first word is sung, so the text follows the song.
            int totalWords = verse.text().trim().split("\\s+").length;
            // Real word times when the song has them; otherwise spread the phrases over the line by word count.
            long startMs = starts.length >= totalWords && wordIdx < starts.length ? starts[wordIdx]
                    : Math.round(total * .85f * wordIdx / totalWords);
            float outMs = Math.min(Math.max(fadeMs, 400f), Math.max(1f, (total - startMs) * .35f));
            float outT = verse.remaining() >= outMs ? 1f : Math.max(0f, verse.remaining() / outMs);
            boolean fall = exit.getIndex() == 1;
            float outA = fall ? 1f : outT; // in fall mode every letter fades on its own
            int firstWord = wordIdx;
            wordIdx += chunks.get(i).trim().split("\\s+").length;
            float enterMs = Math.max(1f, Math.min(fadeMs * .55f, (total - startMs) * .22f));
            float inT = Math.min(1f, Math.max(0f, (verse.elapsed() - startMs) / enterMs));
            inT = inT * inT * (3 - 2 * inT);
            float alpha = inT * outA;
            if (alpha < .02f || outT < .01f) continue;
            // Place it where the player looks; if they turn away while it is still on, bring it back into view.
            boolean away = placed[i] && (Math.abs(wrap(phYaw[i] - yaw)) > 45f || Math.abs(phPitch[i] - pitch) > 28f);
            if (!placed[i] || away) { placed[i] = true; phYaw[i] = yaw; phPitch[i] = pitch; placedAt[i] = System.currentTimeMillis(); }
            float local = Math.min(1f, (System.currentTimeMillis() - placedAt[i]) / enterMs);
            local = local * local * (3 - 2 * local);
            if (local < inT) { inT = local; alpha = inT * outA; }
            float anchorYaw = phYaw[i], anchorPitch = phPitch[i];
            String text = chunks.get(i);
            int slot = i;
            rnd.setSeed(verse.text().hashCode() * 31L + i * 997L);
            float azDeg = (SLOT_AZ[slot] * spreadK + (rnd.nextFloat() - .5f) * 4f) * near;
            float elDeg = height.get() + (SLOT_EL[slot] * spreadK + (rnd.nextFloat() - .5f) * 2f - (1f - inT) * 2f) * near;
            float dist = blocks * (.7f + rnd.nextFloat() * .5f);
            float tilt = (float)Math.toRadians((rnd.nextFloat() - .5f) * 24f);
            float em = baseEm * (.9f + rnd.nextFloat() * .3f);
            float wUnits = Msdf.textWidth(text);
            // The whole phrase must fit: at most ~26 degrees wide at the neutral distance.
            float angW = wUnits * em;
            if (angW > .46f) em *= .46f / angW;
            float unit = em * near * dist;

            // Rotate the local phrase direction into the world once, including at the poles.
            double az = Math.toRadians(azDeg), el = Math.toRadians(elDeg);
            double yawRad = Math.toRadians(anchorYaw), b = Math.toRadians(anchorPitch);
            double right = Math.sin(az) * Math.cos(el), up = Math.sin(el);
            double forward = Math.cos(az) * Math.cos(el);
            double horizontal = forward * Math.cos(b) + up * Math.sin(b);
            float cx = (float)(dist * (-horizontal * Math.sin(yawRad) - right * Math.cos(yawRad)));
            float cy = (float)(dist * (up * Math.cos(b) - forward * Math.sin(b)));
            float cz = (float)(dist * (horizontal * Math.cos(yawRad) - right * Math.sin(yawRad)));
            // Animation: pop-in with a little overshoot, slow floating, rise on the way in and out.
            int mode = anim.getIndex();
            float k = motion.get() / 100f, scale = 1f;
            if (mode == 1 || mode == 3) {
                double t = System.nanoTime() / 1e9;
                float bob = (float)Math.sin(t * 1.1 + i * 2.1) * .07f * k;
                float sway = (float)Math.sin(t * .8 + i * 1.7) * .09f * k;
                float rise = -(1f - inT) * .35f * k + (1f - outA) * .4f * k;
                cx += ux * (bob + rise) + rx * sway;
                cy += uy * (bob + rise) + ry * sway;
                cz += uz * (bob + rise) + rz * sway;
            }
            if (mode == 2 || mode == 3) {
                float x = inT - 1f;
                float back = 1f + 2.70158f * x * x * x + 1.70158f * x * x;
                scale = (.7f + .3f * Math.max(0f, back)) * (1f - (1f - outA) * .1f * k);
                if (inT < 1f) scale = Math.max(.05f, scale);
            }
            // A plane tilted about the vertical axis: a slightly different viewpoint on each phrase.
            float ct = (float)Math.cos(tilt), st = (float)Math.sin(tilt);
            float us = unit * scale;
            float prx = (rx * ct + fx * st) * us, pry = (ry * ct + fy * st) * us, prz = (rz * ct + fz * st) * us;

            int totalInLine = verse.text().trim().split("\\s+").length;
            if (!fall || outT >= 1f) {
                int pos = 0;
                for (String word : text.split(" ")) {
                    // Karaoke reveal: a word waits faintly, then lights up and settles when it is sung.
                    long start = starts.length >= totalInLine && firstWord < starts.length ? starts[firstWord]
                            : Math.round(total * .85f * firstWord / totalInLine);
                    float q = shine.get() ? Math.clamp((verse.elapsed() - start) / 220f, 0f, 1f) : 1f;
                    q = q * q * (3 - 2 * q);
                    float off = Msdf.textWidth(text.substring(0, pos)) + (Msdf.textWidth(word) - wUnits) * .5f;
                    float lift = mode == 0 || !shine.get() ? 0f : (float)Math.sin(Math.PI * q) * .12f * k * us;
                    float opacity = alpha * (.38f + .62f * q);
                    Msdf.billboardText(ctx, word, cx + prx * off + ux * lift, cy + pry * off + uy * lift,
                            cz + prz * off + uz * lift, prx, pry, prz, ux * us, uy * us, uz * us,
                            (Math.round(255 * opacity) << 24) | (firstWord == accented ? accentRgb : 0xffffff), false);
                    firstWord++;
                    pos += word.length() + 1;
                }
            } else {
                // Letters drop one by one: random order, accelerating fall, small sideways drift, fading out.
                float p = 1f - outT, whole = Msdf.textWidth(text);
                Random lr = new Random(text.hashCode() * 17L + i);
                int wordAt = firstWord;
                for (int c = 0; c < text.length(); c++) {
                    char ch = text.charAt(c);
                    float d = lr.nextFloat() * .55f, drift = (lr.nextFloat() - .5f) * 1.2f * k;
                    if (ch == ' ') { wordAt++; continue; }
                    float q = Math.min(1f, Math.max(0f, (p - d * .6f) / .67f));
                    float pre = Msdf.textWidth(text.substring(0, c)), wc = Msdf.textWidth(String.valueOf(ch));
                    float off = pre + wc * .5f - whole * .5f + drift * q;
                    float drop = q * q * 7f * k;
                    float a = alpha * (1f - q * q);
                    if (a < .02f) continue;
                    Msdf.billboardText(ctx, String.valueOf(ch), cx + prx * off - ux * us * drop,
                            cy + pry * off - uy * us * drop, cz + prz * off - uz * us * drop,
                            prx, pry, prz, ux * us, uy * us, uz * us,
                            (Math.round(255 * a) << 24) | (wordAt == accented ? accentRgb : 0xffffff), false);
                }
            }
        }
    }
}
