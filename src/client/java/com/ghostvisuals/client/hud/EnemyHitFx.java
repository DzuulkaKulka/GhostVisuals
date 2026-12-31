package com.ghostvisuals.client.hud;

import com.ghostvisuals.client.gui.RenderUtils;
import com.ghostvisuals.client.gui.Theme;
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
        pose.translate(cx + side * .9f * kick, cy - .5f * kick);
        if (active) {
            pose.rotate(side * .035f * kick);
            pose.scale(1f - .05f * kick, 1f + .02f * kick);
        }
        net.minecraft.client.gui.components.PlayerFaceExtractor.extractRenderState(ctx,face.getSkin(),-15,-15,30);
        if (active && seconds < .135f) {
            float fade = 1f - seconds / .135f;
            RenderUtils.rounded(ctx, -15f, -15f, 30f, 30f, 0f,
                    Theme.withAlpha(0xFF4141, .37f * fade * fade * alpha));
        }
        pose.popMatrix();
    }

    /** Bits of all kinds bursting out of the head, different with every hit. */
    static void burst(GuiGraphicsExtractor ctx, float cx, float cy, float seconds, int seed, float alpha) {
        if (seconds < 0f || seconds >= .85f || alpha <= 0f) return;
        int accent = Theme.accent() & 0xFFFFFF;
        int[] colors = {accent, 0xFF5A5A, 0xFFFFFF, 0xFFC24A, accent, 0xFF8A3D};
        var random = new java.util.Random(seed * 0x9E3779B97F4A7C15L);
        random.nextInt();
        int count = 13 + random.nextInt(5);
        for (int i = 0; i < count; i++) {
            double angle = (i + random.nextFloat() * .9f) / count * Math.PI * 2;
            float speed = 26f + 42f * random.nextFloat(), life = .42f + .4f * random.nextFloat(), spin = (random.nextFloat() - .5f) * 14f;
            float size = 1.8f + 2.4f * random.nextFloat();
            int kind = random.nextInt(4), rgb = colors[random.nextInt(colors.length)];
            float t = seconds / life;
            if (t >= 1f) continue;
            // a quick start slowed by the air, then gravity takes over
            float way = speed * (1f - (float) Math.exp(-4.2f * seconds)) / 4.2f * 2.1f;
            float x = cx + (float) Math.cos(angle) * (9f + way), y = cy + (float) Math.sin(angle) * (9f + way) - 5f * seconds + 34f * seconds * seconds;
            float now = size * (t < .1f ? .5f + 5f * t : 1f - .55f * t), opacity = alpha * Math.min(1f, 2.6f * (1f - t));
            int color = HudStyle.a(0xFF000000 | rgb, opacity);
            var pose = ctx.pose();
            pose.pushMatrix();
            pose.translate(x, y);
            pose.rotate((float) angle + spin * seconds);
            switch (kind) {
                case 0 -> RenderUtils.dot(ctx, 0f, 0f, now * .55f, color);
                case 1 -> RenderUtils.rounded(ctx, -now / 2f, -now / 2f, now, now, now * .15f, color);
                case 2 -> RenderUtils.rounded(ctx, -now * .85f, -now * .22f, now * 1.7f, now * .44f, now * .2f, color);
                default -> {
                    RenderUtils.rounded(ctx, -now * .85f, -now * .17f, now * 1.7f, now * .34f, now * .17f, color);
                    RenderUtils.rounded(ctx, -now * .17f, -now * .85f, now * .34f, now * 1.7f, now * .17f, color);
                }
            }
            pose.popMatrix();
        }
    }

    private static float smooth(float t) {
        return t * t * (3f - 2f * t);
    }
}