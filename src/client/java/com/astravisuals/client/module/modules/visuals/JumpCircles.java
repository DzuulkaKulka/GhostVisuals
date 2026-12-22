package com.astravisuals.client.module.modules.visuals;

import com.astravisuals.client.module.Category;
import com.astravisuals.client.module.Module;
import com.astravisuals.client.module.setting.ColorSetting;
import com.astravisuals.client.module.setting.BooleanSetting;
import com.astravisuals.client.module.setting.ModeSetting;
import com.astravisuals.client.module.setting.NumberSetting;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A circle spreading on the ground from where somebody jumped. */
public final class JumpCircles extends Module {
    private final ModeSetting style = add(new ModeSetting("Style", new String[]{"Ring", "Double", "Disc", "Spikes"}, 0));
    private final ColorSetting color = add(new ColorSetting("Color"));
    private final NumberSetting radius = add(new NumberSetting("Size", 1.4f, 0.6f, 3f, 0.1f));
    private final NumberSetting duration = add(new NumberSetting("Duration", 0.9f, 0.3f, 2.5f, 0.1f, "s"));
    private final BooleanSetting others = add(new BooleanSetting("Other players too", false));

    private record Circle(Vec3 at, long born) {}

    private final List<Circle> circles = new ArrayList<>();
    private final Map<Integer, Vec3> grounded = new HashMap<>();

    public JumpCircles() {
        super("JumpCircles", "Circles on the ground when you jump", Category.VISUALS);
        LevelRenderEvents.COLLECT_SUBMITS.register(this::render);
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            grounded.clear();
            circles.clear();
            return;
        }
        for (Player player : mc.level.players()) {
            if (player != mc.player && (!others.get() || player.isInvisible() || player.distanceToSqr(mc.player) > 32 * 32)) continue;
            Vec3 at = player.position();
            if (player.onGround()) {
                grounded.put(player.getId(), at);
                continue;
            }
            Vec3 from = grounded.remove(player.getId());
            // left the ground going up: a jump, not a step off a ledge
            if (from != null && at.y > from.y + 0.15 && !player.getAbilities().flying && !player.isInWater()
                    && !player.onClimbable()) {
                circles.add(new Circle(from, System.currentTimeMillis()));
            }
        }
    }

    @Override
    protected void onDisable() {
        circles.clear();
        grounded.clear();
    }

    private void render(LevelRenderContext ctx) {
        if (!isEnabled() || circles.isEmpty()) return;
        long now = System.currentTimeMillis();
        long life = (long) (duration.get() * 1000);
        circles.removeIf(c -> now - c.born > life);
        List<Circle> copy = List.copyOf(circles);
        int mode = style.getIndex();
        WorldDraw.submit(ctx, WorldDraw.WHITE, (m, vc) -> {
            for (Circle circle : copy) {
                float t = (now - circle.born) / (float) life;
                float grow = 1f - (1f - t) * (1f - t) * (1f - t);
                float alpha = 1f - t * t;
                Vector3f middle = WorldDraw.relative(circle.at).add(0, 0.03f, 0);
                ring(vc, m, middle, radius.get() * grow, 0.09f, alpha);
                if (mode == 1) ring(vc, m, middle, radius.get() * grow * 0.62f, 0.05f, alpha * 0.8f);
                if (mode == 2) ring(vc, m, middle, radius.get() * grow, radius.get() * grow, alpha * 0.45f);
                if (mode == 3) {
                    for (int i = 0; i < 16; i++) {
                        float a = WorldDraw.TAU * i / 16 + t * 1.5f;
                        WorldDraw.line(vc, m, WorldDraw.circle(middle, radius.get() * grow, a, 0),
                                WorldDraw.circle(middle, radius.get() * grow, a, 0.5f * (1f - t)), 0.02f,
                                WorldDraw.argb(alpha, WorldDraw.color(color, i / 16f)));
                    }
                }
            }
        });
    }

    /** A flat band with a bright outer edge fading inwards, visible from above and below. */
    private void ring(com.mojang.blaze3d.vertex.VertexConsumer vc, com.mojang.blaze3d.vertex.PoseStack.Pose m,
                      Vector3f middle, float outer, float width, float alpha) {
        int steps = 64;
        float inner = Math.max(0, outer - width * 3);
        for (int i = 0; i < steps; i++) {
            float a = WorldDraw.TAU * i / steps, b = WorldDraw.TAU * (i + 1) / steps;
            int c = WorldDraw.color(color, i / (float) steps);
            Vector3f oa = WorldDraw.circle(middle, outer, a, 0), ob = WorldDraw.circle(middle, outer, b, 0);
            Vector3f ia = WorldDraw.circle(middle, inner, a, 0), ib = WorldDraw.circle(middle, inner, b, 0);
            WorldDraw.quad(vc, m, oa, ob, ib, ia, WorldDraw.argb(alpha, c), WorldDraw.argb(0, c));
            WorldDraw.quad(vc, m, ia, ib, ob, oa, WorldDraw.argb(0, c), WorldDraw.argb(alpha, c));
        }
    }
}
