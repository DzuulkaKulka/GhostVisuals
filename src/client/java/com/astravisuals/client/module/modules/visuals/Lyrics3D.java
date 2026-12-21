package com.astravisuals.client.module.modules.visuals;

import com.astravisuals.client.gui.Msdf;
import com.astravisuals.client.gui.Theme;
import com.astravisuals.client.hud.Lyrics;
import com.astravisuals.client.hud.MediaBridge;
import com.astravisuals.client.module.Category;
import com.astravisuals.client.module.Module;
import com.astravisuals.client.module.setting.BooleanSetting;
import com.astravisuals.client.module.setting.ModeSetting;
import com.astravisuals.client.module.setting.NumberSetting;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Lyrics hung in the air in front of the player: short phrases appear one by one in different places. */
public final class Lyrics3D extends Module {
    private final NumberSetting height = add(new NumberSetting("Height", 2, -20, 30, 1, "°"));
    private final NumberSetting size = add(new NumberSetting("Size", 100, 40, 200, 5, "%"));
    private final NumberSetting spread = add(new NumberSetting("Spread", 100, 40, 160, 5, "%"));
    private final NumberSetting fade = add(new NumberSetting("Transition", 600, 200, 1200, 20, " ms"));
    private final ModeSetting anim = add(new ModeSetting("Animation", new String[]{"Off", "Float", "Pop", "Float + Pop"}, 3));
    private final ModeSetting exit = add(new ModeSetting("Exit", new String[]{"Fade", "Letters fall"}, 1));
    private final NumberSetting motion = add(new NumberSetting("Motion", 100, 20, 200, 10, "%"));
    private final BooleanSetting shadow = add(new BooleanSetting("Shadow", true));
    private final BooleanSetting dynamic = add(new BooleanSetting("Dynamic color", true));
    private final BooleanSetting accent = add(new BooleanSetting("Accent color", false));

    private static final float[] SLOT_AZ = {-13f, 11f, -3f};
    private static final float[] SLOT_EL = {13f, 4f, -4f};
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

    private static int hsv(float h, float s, float v) {
        h = (h - (float)Math.floor(h)) * 6f;
        int i = (int)h;
        float f = h - i, p = v * (1 - s), q = v * (1 - s * f), t = v * (1 - s * (1 - f));
        float r, g, b;
        switch (i) {
            case 0 -> { r = v; g = t; b = p; }
            case 1 -> { r = q; g = v; b = p; }
            case 2 -> { r = p; g = v; b = t; }
            case 3 -> { r = p; g = q; b = v; }
            case 4 -> { r = t; g = p; b = v; }
            default -> { r = v; g = p; b = q; }
        }
        return (Math.round(r * 255) << 16) | (Math.round(g * 255) << 8) | Math.round(b * 255);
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
        var verse = lyrics.verse(media.title(), media.artist(), media.position() + .4f, media.duration());
        if (verse == null) return;
        Minecraft mc = Minecraft.getInstance();
        var cam = mc.getCameraEntity();
        if (cam == null) return;
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        float yaw = cam.getViewYRot(pt), pitch = cam.getViewXRot(pt);

        // Phrases hang in the world: each one is placed where the player looks when it appears and stays there.
        if (!verse.text().equals(lastText)) {
            java.util.Arrays.fill(placed, false);
            lastText = verse.text();
        }

        // Live camera basis (no roll) so every phrase stays a straight horizontal line on screen.
        double yr = Math.toRadians(yaw), pr = Math.toRadians(pitch);
        float fx = (float)(-Math.sin(yr) * Math.cos(pr)), fy = (float)-Math.sin(pr), fz = (float)(Math.cos(yr) * Math.cos(pr));
        float rx = (float)-Math.cos(yr), ry = 0f, rz = (float)-Math.sin(yr);
        float ux = ry * fz - rz * fy, uy = rz * fx - rx * fz, uz = rx * fy - ry * fx;

        List<String> chunks = phrases(verse.text());
        long total = verse.elapsed() + verse.remaining();
        float stagger = Math.min(300f, total * .2f / Math.max(1, chunks.size()));
        float fadeMs = Math.max(1f, fade.get());
        float outMs = Math.min(Math.max(fadeMs, 400f), total * .35f);
        float outT = verse.remaining() >= outMs ? 1f : Math.max(0f, verse.remaining() / outMs);
        boolean fall = exit.getIndex() == 1;
        float outA = fall ? 1f : outT; // in fall mode every letter fades on its own
        float spreadK = spread.get() / 100f;
        float baseEm = .1f * size.get() / 100f;

        Random rnd = new Random(verse.text().hashCode() * 31L + 7);
        List<Integer> slots = new ArrayList<>(List.of(0, 1, 2));
        java.util.Collections.shuffle(slots, rnd);
        float hue0 = (media.position() * .035f) % 1f;

        long[] starts = lyrics.wordStarts();
        int wordIdx = 0;
        for (int i = 0; i < chunks.size(); i++) {
            // A phrase appears when its first word is sung, so the text follows the song.
            int totalWords = verse.text().trim().split("\\s+").length;
            // Real word times when the song has them; otherwise spread the phrases over the line by word count.
            long startMs = starts.length >= totalWords && wordIdx < starts.length ? starts[wordIdx]
                    : Math.round(total * .85f * wordIdx / totalWords);
            wordIdx += chunks.get(i).trim().split("\\s+").length;
            float inT = Math.min(1f, Math.max(0f, (verse.elapsed() - startMs) / Math.max(350f, fadeMs)));
            inT = inT * inT * (3 - 2 * inT);
            float alpha = inT * outA;
            if (alpha < .02f || outT < .01f) continue;
            // Place it where the player looks; if they turn away while it is still on, bring it back into view.
            boolean away = placed[i] && (Math.abs(wrap(phYaw[i] - yaw)) > 60f || Math.abs(phPitch[i] - pitch) > 45f);
            if (!placed[i] || away) { placed[i] = true; phYaw[i] = yaw; phPitch[i] = pitch; placedAt[i] = System.currentTimeMillis(); }
            float local = Math.min(1f, (System.currentTimeMillis() - placedAt[i]) / Math.max(350f, fadeMs));
            local = local * local * (3 - 2 * local);
            if (local < inT) { inT = local; alpha = inT * outA; }
            float anchorYaw = phYaw[i], anchorPitch = phPitch[i];
            String text = chunks.get(i);
            int slot = slots.get(i);
            float azDeg = SLOT_AZ[slot] * spreadK + (rnd.nextFloat() - .5f) * 4f;
            float elDeg = SLOT_EL[slot] * spreadK + height.get() + (rnd.nextFloat() - .5f) * 2f - anchorPitch * .5f - (1f - inT) * 2f;
            float dist = 3.5f + rnd.nextFloat() * 2.5f;
            float tilt = (float)Math.toRadians((rnd.nextFloat() - .5f) * 24f);
            float em = baseEm * (.9f + rnd.nextFloat() * .3f);
            float wUnits = Msdf.textWidth(text);
            // The whole phrase must fit: at most ~24 degrees wide.
            float angW = wUnits * em;
            if (angW > .46f) em *= .46f / angW;
            float unit = em * dist;

            float az = (float)Math.toRadians(anchorYaw + 180f + azDeg), el = (float)Math.toRadians(elDeg);
            float ce = (float)Math.cos(el);
            float cx = dist * ce * (float)Math.sin(az), cy = dist * (float)Math.sin(el), cz = -dist * ce * (float)Math.cos(az);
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

            int rgb;
            if (dynamic.get()) rgb = hsv(hue0 + i * .13f + slot * .05f, .5f, 1f);
            else rgb = accent.get() ? Theme.accent() & 0xffffff : 0xffffff;
            if (fall && outT < 1f) {
                // Letters drop one by one: random order, accelerating fall, small sideways drift, fading out.
                float p = 1f - outT, whole = Msdf.textWidth(text);
                Random lr = new Random(text.hashCode() * 17L + i);
                for (int c = 0; c < text.length(); c++) {
                    char ch = text.charAt(c);
                    float d = lr.nextFloat() * .55f, drift = (lr.nextFloat() - .5f) * 1.2f * k;
                    if (ch == ' ') continue;
                    float q = Math.min(1f, Math.max(0f, (p - d * .6f) / .4f));
                    float pre = Msdf.textWidth(text.substring(0, c)), wc = Msdf.textWidth(String.valueOf(ch));
                    float off = pre + wc * .5f - whole * .5f + drift * q;
                    float drop = q * q * 7f * k;
                    float a = alpha * (1f - q * q);
                    if (a < .02f) continue;
                    Msdf.billboardText(ctx, String.valueOf(ch), cx + prx * off - ux * us * drop,
                            cy + pry * off - uy * us * drop, cz + prz * off - uz * us * drop,
                            prx, pry, prz, ux * us, uy * us, uz * us,
                            (Math.round(255 * a) << 24) | rgb, shadow.get());
                }
            } else {
                Msdf.billboardText(ctx, text, cx, cy, cz, prx, pry, prz, ux * us, uy * us, uz * us,
                        (Math.round(255 * alpha) << 24) | rgb, shadow.get());
            }
        }
    }
}
