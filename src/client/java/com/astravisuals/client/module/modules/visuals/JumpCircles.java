package com.astravisuals.client.module.modules.visuals;

import com.astravisuals.client.module.Category;
import com.astravisuals.client.module.Module;
import com.astravisuals.client.module.setting.BooleanSetting;
import com.astravisuals.client.module.setting.ColorSetting;
import com.astravisuals.client.module.setting.ModeSetting;
import com.astravisuals.client.module.setting.NumberSetting;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** A circle spreading on the ground from where somebody jumped. It lies on the blocks, also over steps and slabs. */
public final class JumpCircles extends Module {
    private static final int SPIKES = 3, RUNE = 4;
    /** Ground is looked up every half a block. */
    private static final float CELL = 0.5f;
    private static final int MAX_CIRCLES = 40;

    private final ModeSetting style = add(new ModeSetting("Style",
            new String[]{"Ring", "Double", "Disc", "Spikes", "Magic circle", "Ripples", "Hexagons", "Flower"}, 0));
    private final ColorSetting color = add(new ColorSetting("Color"));
    private final ColorSetting second = add(new ColorSetting("Second color"));
    private final NumberSetting radius = add(new NumberSetting("Size", 1.4f, 0.6f, 3f, 0.1f));
    private final NumberSetting duration = add(new NumberSetting("Duration", 0.9f, 0.3f, 2.5f, 0.1f, "s"));
    private final BooleanSetting sparks = add(new BooleanSetting("Sparks", true));
    private final BooleanSetting landing = add(new BooleanSetting("On landing too", false));
    private final BooleanSetting others = add(new BooleanSetting("Other players too", false));

    /** The ground around one jump: heights relative to it, NaN where there is nothing to lie on. */
    private record Circle(Vec3 at, long born, int seed, int side, float startX, float startZ, float[] ground) {}

    private final List<Circle> circles = new ArrayList<>();
    private final Map<Integer, Vec3> grounded = new HashMap<>();
    /** The highest point of players in the air, to tell a landing from a step down. */
    private final Map<Integer, Double> airborne = new HashMap<>();
    private int counter;

    public JumpCircles() {
        super("JumpCircles", "Glowing circles on the ground when you jump", Category.VISUALS);
        LevelRenderEvents.COLLECT_SUBMITS.register(this::render);
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            onDisable();
            return;
        }
        for (Player player : mc.level.players()) {
            if (player != mc.player && (!others.get() || player.isInvisible() || player.distanceToSqr(mc.player) > 32 * 32)) continue;
            Vec3 at = player.position();
            int id = player.getId();
            boolean dry = !player.getAbilities().flying && !player.isInWater() && !player.onClimbable();
            if (player.onGround()) {
                grounded.put(id, at);
                Double top = airborne.remove(id);
                if (landing.get() && top != null && top > at.y + 0.6 && dry) spawn(mc.level, at);
                continue;
            }
            airborne.merge(id, at.y, Math::max);
            Vec3 from = grounded.remove(id);
            // left the ground going up: a jump, not a step off a ledge
            if (from != null && at.y > from.y + 0.15 && dry) spawn(mc.level, from);
        }
    }

    @Override
    protected void onDisable() {
        circles.clear();
        grounded.clear();
        airborne.clear();
    }

    private void spawn(ClientLevel level, Vec3 at) {
        float reach = radius.get() / 0.84f;
        float startX = (float) (Math.floor((at.x - reach) / CELL) * CELL - at.x);
        float startZ = (float) (Math.floor((at.z - reach) / CELL) * CELL - at.z);
        int side = (int) Math.ceil(reach * 2 / CELL) + 1;
        float[] ground = new float[side * side];
        for (int i = 0; i < side; i++) {
            for (int j = 0; j < side; j++) {
                ground[i * side + j] = (float) (height(level, at.x + startX + (i + 0.5) * CELL, at.y,
                        at.z + startZ + (j + 0.5) * CELL) - at.y);
            }
        }
        if (circles.size() >= MAX_CIRCLES) circles.removeFirst();
        circles.add(new Circle(at, System.nanoTime(), counter++, side, startX, startZ, ground));
    }

    /** The top of what one could stand on at this spot, at most one block up or one and a half down. */
    private static double height(ClientLevel level, double x, double y, double z) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        double inX = x - Math.floor(x), inZ = z - Math.floor(z);
        int feet = (int) Math.floor(y + 0.01);
        for (int by = feet + 1; by >= feet - 2; by--) {
            pos.set(Math.floor(x), by, Math.floor(z));
            var shape = level.getBlockState(pos).getCollisionShape(level, pos);
            if (shape.isEmpty()) continue;
            double top = shape.max(Direction.Axis.Y, inX, inZ);
            if (!Double.isFinite(top)) continue;
            top += by;
            if (top > y + 1.05) return Double.NaN; // a wall
            return top < y - 1.55 ? Double.NaN : top;
        }
        return Double.NaN;
    }

    private void render(LevelRenderContext ctx) {
        if (!isEnabled() || circles.isEmpty()) return;
        long now = System.nanoTime();
        double life = duration.get() * 1e9;
        circles.removeIf(c -> now - c.born > life);
        if (circles.isEmpty()) return;
        List<Circle> copy = List.copyOf(circles);
        WorldFx.submit(ctx, fx -> {
            for (Circle circle : copy) draw(fx, circle, (float) ((now - circle.born) / life));
        });
    }

    private void draw(WorldFx fx, Circle circle, float t) {
        int mode = style.getIndex();
        float slow = 1 - t;
        float grow = 1 - slow * slow * slow;
        // the magic circle opens quickly and then stays for a while
        if (mode == RUNE) grow = 1 - (float) Math.pow(slow, 6);
        float alpha = Math.min(1, t * 14) * (1 - t * t * t);
        float spin = WorldFx.turn(circle.seed * 0.13 + t * duration.get() * 0.16);
        boolean rainbow = color.get() == ColorSetting.RAINBOW;
        int first = WorldFx.color(color, 0), other = WorldFx.second(second, first, 0);

        fx.at.set(WorldDraw.relative(circle.at));
        fx.fade = alpha;
        float far = fx.at.length();
        // further away the depth buffer is coarser, so the picture has to float a little higher
        float lift = 0.012f + far * 0.0016f;
        float reach = radius.get() / 0.84f;
        fx.second(other).shape(WorldFx.CIRCLE + mode + (rainbow ? 100 : 0), grow, spin, t);
        for (int i = 0; i < circle.side; i++) {
            for (int j = 0; j < circle.side; j++) {
                float y = circle.ground[i * circle.side + j];
                if (Float.isNaN(y)) continue;
                float x0 = Math.max(-reach, circle.startX + i * CELL), x1 = Math.min(reach, circle.startX + (i + 1) * CELL);
                float z0 = Math.max(-reach, circle.startZ + j * CELL), z1 = Math.min(reach, circle.startZ + (j + 1) * CELL);
                if (x1 <= x0 || z1 <= z0) continue;
                y += lift;
                fx.vertex(x0, y, z0, x0 / reach, z0 / reach, 1, first);
                fx.vertex(x0, y, z1, x0 / reach, z1 / reach, 1, first);
                fx.vertex(x1, y, z1, x1 / reach, z1 / reach, 1, first);
                fx.vertex(x1, y, z0, x1 / reach, z0 / reach, 1, first);
            }
        }
        if (mode == SPIKES) crown(fx, circle, t, grow, spin, first, other, rainbow);
        if (sparks.get() && far < 24) sparks(fx, circle, t, grow, first, other, rainbow);
        fx.fade = 1;
    }

    /** Blades of light standing on the ring. */
    private void crown(WorldFx fx, Circle circle, float t, float grow, float spin, int first, int other, boolean rainbow) {
        int blades = 32;
        float r = radius.get() * grow;
        for (int i = 0; i < blades; i++) {
            float a = WorldFx.TAU * i / blades - spin * WorldFx.TAU * 0.5f;
            float x = (float) Math.cos(a) * r, z = (float) Math.sin(a) * r;
            float y = groundAt(circle, x, z);
            if (Float.isNaN(y)) continue;
            float tall = (0.22f + 0.24f * WorldFx.hash(circle.seed * 71 + i)) * (1 - t) * radius.get() * 0.8f;
            int rgb = rainbow ? WorldFx.color(color, i / (float) blades) : WorldFx.mix(first, other, 0.5f + 0.5f * (float) Math.cos(a));
            Vector3f foot = new Vector3f(x, y, z), top = new Vector3f(x * 1.06f, y + tall, z * 1.06f);
            fx.ribbon(new Vector3f[]{foot, top}, new float[]{0.05f, 0.004f}, new float[]{0.95f, 0.2f}, new int[]{rgb, rgb}, 0.22f, 0.5f);
        }
        fx.second(other);
    }

    private void sparks(WorldFx fx, Circle circle, float t, float grow, int first, int other, boolean rainbow) {
        int count = Math.round(10 + radius.get() * 6);
        for (int i = 0; i < count; i++) {
            int seed = circle.seed * 131 + i * 7;
            float a = WorldFx.TAU * WorldFx.hash(seed), speed = WorldFx.hash(seed + 1);
            float r = radius.get() * grow * (0.72f + 0.34f * speed);
            float x = (float) Math.cos(a) * r, z = (float) Math.sin(a) * r;
            float ground = groundAt(circle, x, z);
            if (Float.isNaN(ground)) ground = 0;
            float own = Math.min(1, t * (1.05f + 0.7f * WorldFx.hash(seed + 2)));
            float y = ground + 0.04f + (0.25f + 0.55f * WorldFx.hash(seed + 3)) * (float) Math.sin(own * Math.PI * 0.8) * 0.8f;
            float blink = 0.65f + 0.35f * (float) Math.sin(t * 30 + i * 2.4f);
            int rgb = rainbow ? WorldFx.color(color, a / WorldFx.TAU) : WorldFx.mix(first, other, speed);
            float half = (0.035f + 0.04f * WorldFx.hash(seed + 4)) * (1 - own * 0.6f);
            if (i % 4 == 0) fx.star(new Vector3f(x, y, z), half * 2.2f, (1 - own) * blink, rgb);
            else fx.ball(new Vector3f(x, y, z), half, 1, (1 - own) * blink, rgb);
        }
    }

    private static float groundAt(Circle circle, float x, float z) {
        int i = (int) Math.floor((x - circle.startX) / CELL), j = (int) Math.floor((z - circle.startZ) / CELL);
        return i < 0 || j < 0 || i >= circle.side || j >= circle.side ? Float.NaN : circle.ground[i * circle.side + j];
    }
}
