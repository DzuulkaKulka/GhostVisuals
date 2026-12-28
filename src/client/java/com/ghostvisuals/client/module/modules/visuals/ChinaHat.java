package com.ghostvisuals.client.module.modules.visuals;

import com.ghostvisuals.client.emote.Emotes;
import com.ghostvisuals.client.module.Category;
import com.ghostvisuals.client.module.Module;
import com.ghostvisuals.client.module.setting.BooleanSetting;
import com.ghostvisuals.client.module.setting.ColorSetting;
import com.ghostvisuals.client.module.setting.ModeSetting;
import com.ghostvisuals.client.module.setting.NumberSetting;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** A cone hat that sits on the head and follows it. */
public final class ChinaHat extends Module {
    private static final int GLASS = 0, STRAW = 1, NEON = 2, GALAXY = 3;
    private static final int STRAW_COLOR = 0xE8C584;

    private final ModeSetting style = add(new ModeSetting("Style", new String[]{"Glass", "Straw", "Neon", "Galaxy"}, GLASS));
    private final ColorSetting color = add(new ColorSetting("Color"));
    private final ColorSetting second = add(new ColorSetting("Second color").showWhen(() -> style.getIndex() != STRAW));
    private final NumberSetting radius = add(new NumberSetting("Width", 0.62f, 0.35f, 1.1f, 0.01f).asPercent());
    private final NumberSetting height = add(new NumberSetting("Height", 0.28f, 0.08f, 0.6f, 0.01f).asPercent());
    private final NumberSetting opacity = add(new NumberSetting("Opacity", 0.55f, 0.15f, 1f, 0.05f).asPercent().showWhen(() -> style.getIndex() != STRAW));
    private final BooleanSetting sparks = add(new BooleanSetting("Sparks", true).showWhen(() -> style.getIndex() != STRAW));
    private final BooleanSetting others = add(new BooleanSetting("On other players", false));

    public ChinaHat() {
        super("ChinaHat", "A cone hat on your head: glass, straw, neon or galaxy (seen in third person)", Category.VISUALS);
        LevelRenderEvents.COLLECT_SUBMITS.register(this::render);
    }

    private void render(LevelRenderContext ctx) {
        if (!isEnabled()) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer self = mc.player;
        if (self == null || mc.level == null) return;
        for (Player player : mc.level.players()) {
            boolean own = player == self;
            if (own && mc.options.getCameraType().isFirstPerson()) continue;
            if (!own && !others.get()) continue;
            if (player.isInvisible() || player.isSpectator() || player.distanceToSqr(self) > 48 * 48) continue;
            hat(ctx, player);
        }
    }

    /** The head: points given in its own space come out relative to the neck. */
    private record Head(Quaternionf turn) {
        Vector3f put(float x, float y, float z) {
            return turn.transform(new Vector3f(x, y, z));
        }
    }

    private void hat(LevelRenderContext ctx, Player player) {
        float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Head head = new Head(new Quaternionf().rotationY((float) -Math.toRadians(player.getViewYRot(partial)))
                .rotateX((float) Math.toRadians(player.isFallFlying() || player.isSwimming() ? 0 : player.getViewXRot(partial))));
        // the head turns around the neck, a little under the eyes
        Vector3f neck = new Vector3f(0, player.getEyeHeight() - 0.12f, 0);
        Emotes.head(player.getId(), neck, head.turn);
        neck.add(WorldDraw.relative(player.getEyePosition(partial).add(0, -player.getEyeHeight(), 0)));
        float armour = player.getItemBySlot(EquipmentSlot.HEAD).isEmpty() ? 0 : 0.05f;
        float brim = 0.36f + armour, tall = height.get(), r = radius.get();
        int mode = style.getIndex();
        boolean rainbow = color.get() == ColorSetting.RAINBOW;
        int first = mode == STRAW && color.isAuto() ? STRAW_COLOR : WorldFx.color(color, 0);
        int other = WorldFx.second(second, first, 0);
        double time = WorldFx.seconds() + player.getId() * 0.37;
        // straw is lit by the world, the rest shines on its own
        float solid = mode == STRAW ? light(player) : opacity.get();
        int steps = neck.lengthSquared() > 20 * 20 ? 32 : 72;

        WorldFx.submitAbove(ctx, fx -> {
            fx.at.set(neck);
            fx.second(other);
            Vector3f tip = head.put(0, brim + tall, 0);
            Vector3f[] edge = new Vector3f[steps + 1];
            for (int i = 0; i <= steps; i++) {
                float a = WorldFx.TAU * i / steps;
                edge[i] = head.put((float) Math.cos(a) * r, brim, (float) Math.sin(a) * r);
            }
            float spin = WorldFx.turn(time * (mode == GALAXY ? 0.04 : 0.11));
            // the far side first and the near one over it, so the glass looks right without sorting
            for (int side = 0; side < 2; side++) {
                for (int i = 0; i < steps; i++) {
                    Vector3f pa = edge[i], pb = edge[i + 1];
                    boolean outside = outside(neck, tip, pa, pb);
                    if (outside != (side == 1)) continue;
                    fx.shape(WorldFx.CONE + mode + (rainbow ? 100 : 0), solid, spin, outside ? 0 : 1);
                    float u0 = i / (float) steps, u1 = (i + 1) / (float) steps;
                    // cut across the middle: a single long triangle would bend the pattern at the tip
                    float v = 0;
                    for (float next : new float[]{0.22f, 0.55f, 1f}) {
                        put(fx, tip, pa, v, u0, first);
                        put(fx, tip, pa, next, u0, first);
                        put(fx, tip, pb, next, u1, first);
                        put(fx, tip, pb, v, u1, first);
                        v = next;
                    }
                }
            }
            if (mode == STRAW) return;
            rim(fx, edge, first, other, rainbow, time);
            fx.ball(tip, 0.07f + r * 0.05f, 0.9f, 0.9f, rainbow ? WorldFx.color(color, 0) : other);
            if (sparks.get() && neck.lengthSquared() < 24 * 24) sparks(fx, head, brim, r, first, other, rainbow, time);
        });
    }

    private static void put(WorldFx fx, Vector3f tip, Vector3f edge, float v, float u, int rgb) {
        fx.vertex(tip.x + (edge.x - tip.x) * v, tip.y + (edge.y - tip.y) * v, tip.z + (edge.z - tip.z) * v, u, v, 1, rgb);
    }

    /** Whether the camera sees this slice from above. */
    private static boolean outside(Vector3f neck, Vector3f tip, Vector3f a, Vector3f b) {
        Vector3f normal = new Vector3f(b).sub(tip).cross(new Vector3f(a).sub(tip));
        return normal.dot(neck.x + tip.x, neck.y + tip.y, neck.z + tip.z) < 0;
    }

    /** A glowing line along the brim with a brighter spot running around it. */
    private void rim(WorldFx fx, Vector3f[] edge, int first, int other, boolean rainbow, double time) {
        int n = edge.length;
        float[] half = new float[n], alpha = new float[n];
        int[] rgb = new int[n];
        for (int i = 0; i < n; i++) {
            float u = i / (n - 1f);
            float run = (float) Math.pow(0.5 + 0.5 * Math.cos(WorldFx.TAU * (u - time * 0.22)), 6);
            half[i] = 0.045f + 0.02f * run;
            alpha[i] = 0.7f + 0.3f * run;
            rgb[i] = rainbow ? WorldFx.color(color, u) : WorldFx.mix(first, other, run);
        }
        fx.ribbon(edge, half, alpha, rgb, 0.17f, 0.55f);
        fx.second(other);
    }

    /** Little lights falling off the brim. */
    private void sparks(WorldFx fx, Head head, float brim, float r, int first, int other, boolean rainbow, double time) {
        for (int i = 0; i < 14; i++) {
            double cycle = time * (0.45 + 0.25 * WorldFx.hash(i * 5)) + WorldFx.hash(i * 5 + 1);
            float t = WorldFx.turn(cycle);
            int seed = i * 97 + (int) Math.floor(cycle) * 13;
            float a = WorldFx.TAU * (WorldFx.hash(seed) + t * 0.12f);
            float out = r * (1.0f + 0.12f * t);
            Vector3f p = head.put((float) Math.cos(a) * out, brim, (float) Math.sin(a) * out).add(0, -0.42f * t * t, 0);
            float alpha = Math.min(1, t * 8) * (1 - t);
            int rgb = rainbow ? WorldFx.color(color, a / WorldFx.TAU) : WorldFx.mix(first, other, WorldFx.hash(seed + 2));
            if (i % 3 == 0) fx.star(p, 0.07f * (1 - t * 0.5f), alpha, rgb);
            else fx.ball(p, 0.035f * (1 - t * 0.5f), 1, alpha, rgb);
        }
    }

    private static float light(Player player) {
        int level = player.level().getMaxLocalRawBrightness(BlockPos.containing(player.getEyePosition()));
        float l = Math.max(0, Math.min(15, level)) / 15f;
        return 0.22f + 0.78f * l / (4 - 3 * l);
    }
}
