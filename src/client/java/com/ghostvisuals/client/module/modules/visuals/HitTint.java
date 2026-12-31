package com.ghostvisuals.client.module.modules.visuals;

import com.ghostvisuals.client.mixin.OverlayTextureAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.LivingEntity;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Paints a target in a chosen colour for a moment after a hit. The game tints models with one row of a small picture
 * (red when hurt); this puts a second gradient into a row the game never reads and points the struck models at it.
 */
public final class HitTint {
    /** Kept on the model state, so every layer drawn for that target gets the same tint. */
    public interface State {
        int ghost$hitTint();
        void ghost$hitTint(int coords);
    }

    private static final int ROW = 0, LEVELS = 16;
    private static final long HOLD = 260, FADE = 380, QUIET = 900, DEAD = 3000;
    private static final Map<LivingEntity, Long> hits = new IdentityHashMap<>();
    private static int paintedColor, paintedStrength = -1;

    /** What the target being drawn right now is tinted with, or -1; armour is drawn without asking its owner. */
    public static int current = -1;

    private HitTint() {}

    static void strike(LivingEntity target) {
        hits.put(target, System.currentTimeMillis());
    }

    static void clear() {
        hits.clear();
    }

    /** Once per tick: forgets old hits and keeps the gradient in the picked colour. */
    static void tick(int rgb, float strength) {
        if (hits.isEmpty()) return;
        long now = System.currentTimeMillis();
        hits.entrySet().removeIf(e -> now - e.getValue() > DEAD);
        paint(rgb, strength);
    }

    static void paint(int rgb, float strength) {
        int percent = Math.round(Math.max(0, Math.min(1, strength)) * 100);
        rgb &= 0xFFFFFF;
        if (paintedStrength == percent && paintedColor == rgb) return;
        var texture = ((OverlayTextureAccessor) Minecraft.getInstance().gameRenderer.overlayTexture()).ghost$texture();
        var pixels = texture.getPixels();
        if (pixels == null) return;
        paintedStrength = percent;
        paintedColor = rgb;
        for (int i = 0; i < LEVELS; i++) {
            // the picture stores how much of the model's own colour stays
            int stays = Math.round(255 * (1 - percent / 100f * (i + 1) / LEVELS));
            pixels.setPixel(i, ROW, stays << 24 | rgb);
        }
        texture.upload();
    }

    /** Coordinates in the game's tint picture, or -1 to leave the target to the game. */
    public static int coords(LivingEntity entity) {
        if (hits.isEmpty()) return -1;
        Long at = hits.get(entity);
        if (at == null) return -1;
        long age = System.currentTimeMillis() - at;
        float level;
        if (entity.isDeadOrDying() && age < DEAD) level = 1;
        else if (age < HOLD) level = 1;
        else if (age < HOLD + FADE) level = 1 - (age - HOLD) / (float) FADE;
        else if (age < QUIET) level = 0;
        else return -1;
        int step = Math.round(level * LEVELS);
        // no tint at all instead of the red one, which lasts longer than ours
        return step == 0 ? OverlayTexture.NO_OVERLAY : OverlayTexture.pack(step - 1, ROW);
    }
}
