package com.astravisuals.client.hud;

import com.astravisuals.client.gui.RenderUtils;
import com.astravisuals.client.gui.Theme;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.AbstractClientPlayer;

final class EnemyHitFx {
    private EnemyHitFx() {}

    static void draw(GuiGraphicsExtractor ctx, AbstractClientPlayer face, float cx, float cy,
                     float seconds, int seed, float alpha) {
        if (face == null || alpha <= 0f) return;
        boolean active = seconds >= 0f && seconds < .40f;
        int bits = seed * 0x9E3779B9;
        float side = bits < 0 ? -1f : 1f;
        float kick = 0f;
        if (active) {
            // Zero velocity at each turn. A new hit starts centered, without a random initial tilt.
            if (seconds < .055f) kick = smooth(seconds / .055f);
            else if (seconds < .175f) kick = 1f - 1.24f * smooth((seconds - .055f) / .12f);
            else kick = -.24f * (1f - smooth((seconds - .175f) / .225f));
        }

        var pose = ctx.pose();
        pose.pushMatrix();
        pose.translate(cx + side * 1.45f * kick, cy - .85f * kick);
        if (active) {
            pose.rotate(side * .075f * kick);
            pose.scale(1f - .105f * kick, 1f + .035f * kick);
        }
        net.minecraft.client.gui.components.PlayerFaceExtractor.extractRenderState(ctx,face.getSkin(),-15,-15,30);
        if (active && seconds < .135f) {
            float fade = 1f - seconds / .135f;
            RenderUtils.rounded(ctx, -15f, -15f, 30f, 30f, 0f,
                    Theme.withAlpha(0xFF4141, .37f * fade * fade * alpha));
        }
        pose.popMatrix();

        if (!active || seconds >= .32f) return;
        int accent = Theme.accent();
        for (int i = 0; i < 4; i++) {
            bits = bits * 1664525 + 1013904223;
            float jitter = (bits >>> 24) / 255f;
            float t = (seconds - .009f * i) / (.22f + .07f * jitter);
            if (t <= 0f || t >= 1f) continue;
            float travel = t * (2f - t);
            float lane = i - 1.5f;
            // Keep the rightmost fleck inside the gap before the name at cx + 20.
            float x = cx + side * (11f + (6f + jitter) * travel);
            float y = cy + lane * (3f + 5f * travel) - (6f + jitter * 3f) * travel + 5f * t * t;
            float size = (1.7f + jitter * .9f) * (1f - .65f * t);
            float opacity = Math.min(1f, 8f * t) * (1f - t * t);
            RenderUtils.rounded(ctx, x - size * .5f, y - size * .5f, size, size, size * .22f,
                    HudStyle.a(accent, alpha * opacity));
        }
    }

    private static float smooth(float t) {
        return t * t * (3f - 2f * t);
    }
}