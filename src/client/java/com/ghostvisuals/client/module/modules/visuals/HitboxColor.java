package com.ghostvisuals.client.module.modules.visuals;

import com.ghostvisuals.client.module.Category;
import com.ghostvisuals.client.module.Module;
import com.ghostvisuals.client.module.setting.ColorSetting;
import com.ghostvisuals.client.module.setting.BooleanSetting;
import com.ghostvisuals.client.module.setting.ModeSetting;
import com.ghostvisuals.client.module.setting.NumberSetting;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/** Coloured hitboxes: its own outlines, and the same colour for the vanilla F3+B ones. */
public final class HitboxColor extends Module {
    private static HitboxColor instance;
    private final ColorSetting color = add(new ColorSetting("Color", 0xFF4455));
    private final ModeSetting who = add(new ModeSetting("Show on", new String[]{"Players", "All mobs", "Only F3+B"}, 0));
    private final NumberSetting thickness = add(new NumberSetting("Thickness", 2f, 1f, 6f, 0.5f).asPercent().showWhen(this::own));
    private final BooleanSetting redOnHit = add(new BooleanSetting("Red on hit", true).showWhen(this::own));

    public HitboxColor() {
        super("HitboxColor", "Hitboxes in your colour, seen only when not behind a wall", Category.VISUALS);
        instance = this;
        LevelRenderEvents.COLLECT_SUBMITS.register(this::render);
    }

    /** The game draws the F3+B boxes itself, so only their colour can change. */
    private boolean own() {
        return who.getIndex() != 2;
    }

    /** Red on a red box could not be seen, so such a box flashes white. */
    private static boolean reddish(int rgb) {
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
        return r > 170 && g < 120 && b < 130;
    }

    /** Colour of the vanilla F3+B box. */
    public static int vanilla(int original) {
        if (instance == null || !instance.isEnabled() || original != 0xFF00FF00) return original;
        return 0xFF000000 | WorldDraw.color(instance.color, 0);
    }

    private void render(LevelRenderContext ctx) {
        if (!isEnabled() || who.getIndex() == 2) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity == mc.player && mc.options.getCameraType().isFirstPerson()) continue;
            if (who.getIndex() == 0 ? !(entity instanceof Player) : !(entity instanceof LivingEntity)) continue;
            if (entity.isInvisible() || entity.isSpectator() || entity.distanceToSqr(mc.player) > 48 * 48) continue;
            Vec3 shift = entity.getPosition(partial).subtract(entity.position());
            var box = entity.getBoundingBox().move(shift);
            Vector3f min = WorldDraw.relative(new Vec3(box.minX, box.minY, box.minZ));
            Vector3f max = WorldDraw.relative(new Vec3(box.maxX, box.maxY, box.maxZ));
            boolean hurt = redOnHit.get() && entity instanceof LivingEntity living && living.hurtTime > 0;
            int own = WorldDraw.color(color, 0), rgb = !hurt ? own : reddish(own) ? 0xFFFFFF : 0xFF2233;
            // a constant width on screen, so far boxes stay visible
            float half = thickness.get() * 0.0011f * Math.max(2f, new Vector3f(min).add(max).mul(0.5f).length());
            WorldDraw.submit(ctx, WorldDraw.WHITE, (m, vc) -> {
                Vector3f[] p = new Vector3f[8];
                for (int k = 0; k < 8; k++) {
                    p[k] = new Vector3f((k & 1) == 0 ? min.x : max.x, (k & 2) == 0 ? min.y : max.y,
                            (k & 4) == 0 ? min.z : max.z);
                }
                int[][] edges = {{0, 1}, {2, 3}, {4, 5}, {6, 7}, {0, 2}, {1, 3}, {4, 6}, {5, 7}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
                for (int[] e : edges) WorldDraw.line(vc, m, p[e[0]], p[e[1]], half, WorldDraw.argb(1, rgb));
            });
        }
    }
}
