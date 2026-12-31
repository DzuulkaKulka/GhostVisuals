package com.ghostvisuals.client.module.modules.visuals;

import com.ghostvisuals.client.module.Category;
import com.ghostvisuals.client.module.Module;
import com.ghostvisuals.client.module.setting.BooleanSetting;
import com.ghostvisuals.client.module.setting.ColorSetting;
import com.ghostvisuals.client.module.setting.ModeSetting;
import com.ghostvisuals.client.module.setting.NumberSetting;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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
    private static final int SPIKES = 3, RUNE = 4, BLOCKS = 8;
    /** The circle of blocks is wider, a ring needs a few of them to look round. */
    private static final float BLOCKS_WIDER = 2.5f;
    private static final int WAVE = 0, THIN = 1, RIPPLES = 2, SPIRAL = 3, STAR = 4, CHECKERS = 5, PIXELS = 6, BOUNCE = 7, COLLAPSE = 8;
    private static final int OUTWARDS = 0, AROUND = 1, CHECKERED = 2, RANDOM = 3, OVER_TIME = 4;
    /** Ground is looked up every half a block. */
    private static final float CELL = 0.5f;
    private static final int MAX_CIRCLES = 40;

    private final ModeSetting style = add(new ModeSetting("Style",
            new String[]{"Ring", "Double", "Disc", "Spikes", "Magic circle", "Ripples", "Hexagons", "Flower", "Blocks"}, 0));
    private final ModeSetting blockStyle = add(new ModeSetting("Block style",
            new String[]{"Wave", "Thin ring", "Ripples", "Spiral", "Star", "Checkers", "Pixels", "Bounce", "Collapse"}, WAVE)
            .showWhen(this::blocks));
    private final ModeSetting mixing = add(new ModeSetting("Color mix",
            new String[]{"Outwards", "Around", "Checkered", "Random", "Over time"}, OUTWARDS)
            .listed("Outwards", "Around", "Checkered", "Over time", "Random").showWhen(this::blocks));
    private final ColorSetting color = add(new ColorSetting("Color"));
    private final ColorSetting second = add(new ColorSetting("Second color"));
    private final NumberSetting radius = add(new NumberSetting("Size", 1.4f, 0.6f, 3f, 0.1f).asPercent());
    private final NumberSetting duration = add(new NumberSetting("Duration", 0.9f, 0.3f, 2.5f, 0.1f, "s").showWhen(() -> !blocks()));
    private final NumberSetting spread = add(new NumberSetting("Spread time", 0.5f, 0.1f, 3f, 0.1f, "s").showWhen(this::blocks));
    private final NumberSetting stay = add(new NumberSetting("Block color time", 0.6f, 0.2f, 6f, 0.1f, "s").showWhen(this::blocks));
    private final NumberSetting strength = add(new NumberSetting("Color strength", 95f, 20f, 100f, 5f, "%").asPercent().showWhen(this::blocks));
    private final BooleanSetting sparks = add(new BooleanSetting("Sparks", true));
    private final BooleanSetting landing = add(new BooleanSetting("On landing too", false));
    private final BooleanSetting others = add(new BooleanSetting("Other players too", false));

    /** The ground around one jump: heights relative to it, NaN where there is nothing to lie on. */
    private record Circle(Vec3 at, long born, int seed, int side, float startX, float startZ, float[] ground,
                          int mode, float size, int blockStyle, List<Painted> blocks) {}

    /** A block that changes colour when the circle gets to it, {@code away} from the middle (0..1). */
    private record Painted(BlockTint block, float away, float angle, boolean odd, float random) {}

    private final List<Circle> circles = new ArrayList<>();
    private final Map<Integer, Vec3> grounded = new HashMap<>();
    /** The highest point of players in the air, to tell a landing from a step down. */
    private final Map<Integer, Double> airborne = new HashMap<>();
    private int counter;

    public JumpCircles() {
        super("JumpCircles", "Glowing circles on the ground when you jump", Category.VISUALS);
        LevelRenderEvents.COLLECT_SUBMITS.register(this::render);
    }

    private boolean blocks() {
        return style.getIndex() == BLOCKS;
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            onDisable();
            return;
        }
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        for (Player player : mc.level.players()) {
            if (player != mc.player && (!others.get() || player.isInvisible() || player.distanceToSqr(mc.player) > 32 * 32)) continue;
            Vec3 at = player.position();
            int id = player.getId();
            seen.add(id);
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
        // who went away and comes back in the air did not jump from the old place
        grounded.keySet().retainAll(seen);
        airborne.keySet().retainAll(seen);
    }

    @Override
    protected void onDisable() {
        circles.clear();
        grounded.clear();
        airborne.clear();
    }

    private void spawn(ClientLevel level, Vec3 at) {
        int mode = style.getIndex();
        float size = mode == BLOCKS ? radius.get() * BLOCKS_WIDER : radius.get();
        float reach = size / 0.84f;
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
        circles.add(new Circle(at, System.nanoTime(), counter++, side, startX, startZ, ground,
                mode, size, blockStyle.getIndex(), mode == BLOCKS ? paint(level, at, size, blockStyle.getIndex(), counter) : List.of()));
    }

    /** The blocks on top of the ground inside the circle. */
    private static List<Painted> paint(ClientLevel level, Vec3 at, float size, int style, int seed) {
        int midX = (int) Math.floor(at.x), midZ = (int) Math.floor(at.z);
        List<Painted> blocks = new ArrayList<>();
        for (int x = (int) Math.floor(at.x - size); x <= Math.floor(at.x + size); x++) {
            for (int z = (int) Math.floor(at.z - size); z <= Math.floor(at.z + size); z++) {
                double dx = x + 0.5 - at.x, dz = z + 0.5 - at.z, away = Math.sqrt(dx * dx + dz * dz);
                if (away > size) continue;
                int offX = Math.abs(x - midX), offZ = Math.abs(z - midZ);
                if (style == STAR && offX != 0 && offZ != 0 && offX != offZ) continue;
                BlockPos ground = ground(level, x, z, at.y);
                if (ground == null) continue;
                BlockTint block = new BlockTint(level, ground, style == BOUNCE);
                if (!block.isEmpty()) blocks.add(new Painted(block, (float) (away / size), (float) (Math.atan2(dz, dx) / WorldFx.TAU),
                        ((x + z) & 1) != 0, WorldFx.hash(seed * 7919 + x * 131 + z * 17)));
            }
        }
        return blocks;
    }

    /** The block one could stand on in this column, null for walls and holes. */
    private static BlockPos ground(ClientLevel level, int x, int z, double y) {
        int feet = (int) Math.floor(y + 0.01);
        for (int by = feet + 1; by >= feet - 3; by--) {
            BlockPos pos = new BlockPos(x, by, z);
            var shape = level.getBlockState(pos).getCollisionShape(level, pos);
            if (shape.isEmpty()) continue;
            return by + shape.max(Direction.Axis.Y) > y + 1.05 ? null : pos;
        }
        return null;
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
        circles.removeIf(c -> now - c.born > life(c) * 1e9);
        if (circles.isEmpty()) return;
        List<Circle> copy = List.copyOf(circles);
        if (copy.stream().anyMatch(c -> c.mode == BLOCKS)) {
            ctx.submitNodeCollector().submitCustomGeometry(ctx.poseStack(), BlockTint.TYPE, (pose, vc) -> {
                for (Circle circle : copy) repaint(pose, vc, circle, (float) ((now - circle.born) / 1e9));
            });
        }
        WorldFx.submit(ctx, fx -> {
            for (Circle circle : copy) draw(fx, circle, (float) ((now - circle.born) / 1e9 / shown(circle)));
        });
    }

    /** How long a circle exists, in seconds. */
    private float life(Circle circle) {
        return circle.mode == BLOCKS ? Math.max(spread.get() + stay.get(), shown(circle)) : duration.get();
    }

    /** How long its light is seen; the blocks may keep their colour for longer than the sparks above them fly. */
    private float shown(Circle circle) {
        return circle.mode == BLOCKS ? Math.max(0.6f, spread.get() * 1.6f) : duration.get();
    }

    /** The colour goes from block to block; each one flashes, keeps it for a moment and goes back to normal. */
    private void repaint(PoseStack.Pose pose, VertexConsumer vc, Circle circle, float age) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        int how = circle.blockStyle;
        List<Painted> blocks = circle.blocks;
        if (how == BOUNCE) { // their sides are seen, so the closer ones have to cover the ones behind
            blocks = new ArrayList<>(blocks);
            blocks.sort(java.util.Comparator.comparingDouble(p -> -WorldDraw.relative(Vec3.atCenterOf(p.block.pos)).lengthSquared()));
        }
        boolean rainbow = color.get() == ColorSetting.RAINBOW;
        int first = WorldFx.color(color, 0), other = WorldFx.second(second, first, 0);
        for (Painted painted : blocks) {
            float own = progress(how, painted, age);
            if (own <= 0 || own >= 1) continue;
            // broken or replaced in the meantime
            if (level.getBlockState(painted.block.pos) != painted.block.state) continue;
            float leave = Math.max(0, (own - 0.3f) / 0.7f);
            float in = Math.min(1, own * stay.get() * 20);
            float alpha = in * (1 - leave * leave * (3 - 2 * leave)) * strength.get() / 100f;
            // the first flash is short, no matter how long the colour stays
            float heat = in * (float) Math.pow(1 - Math.min(1, own * Math.max(1, stay.get() / 0.6f)), 5) * strength.get() / 100f;
            float part = switch (mixing.getIndex()) {
                case AROUND -> 0.5f - 0.5f * (float) Math.cos(painted.angle * WorldFx.TAU);
                case CHECKERED -> painted.odd ? 1 : 0;
                case RANDOM -> painted.random;
                case OVER_TIME -> Math.min(1, own * 1.4f);
                default -> painted.away;
            };
            float hue = switch (mixing.getIndex()) {
                case OUTWARDS -> painted.away * 0.5f + painted.angle;
                case AROUND -> painted.angle;
                case CHECKERED -> part * 0.5f;
                default -> part;
            };
            int rgb = rainbow ? WorldFx.color(color, hue) : WorldFx.mix(first, other, part);
            Vector3f corner = WorldDraw.relative(Vec3.atLowerCornerOf(painted.block.pos));
            if (how == BOUNCE) {
                float hop = Math.min(1, own * stay.get() / Math.min(0.45f, stay.get() * 0.8f));
                // the ones under the player's feet stay down
                float free = Math.clamp((painted.away * circle.size - 0.9f) / 0.8f, 0, 1);
                corner.y += (float) Math.sin(hop * Math.PI) * 0.5f * free;
            }
            painted.block.draw(pose, vc, corner, alpha, heat, rgb);
        }
    }

    /** How far a block is with its colour: not yet at 0 or less, back to normal at 1 or more. */
    private float progress(int how, Painted p, float age) {
        float wide = spread.get(), keep = stay.get(), away = p.away;
        if (how == RIPPLES) {
            // three rings, one after another
            float thin = keep * 0.3f;
            float since = age - away * wide * 0.8f, gap = (wide * 0.2f + keep - thin) / 2;
            int ring = Math.clamp((int) Math.floor(since / gap), 0, 2);
            return (since - ring * gap) / thin;
        }
        float start = switch (how) {
            case THIN -> away;
            case SPIRAL -> (p.angle + 0.5f) * 0.65f + away * 0.35f;
            case CHECKERS -> away * 0.45f + (p.odd ? 0.55f : 0);
            case PIXELS -> p.random;
            case COLLAPSE -> 1 - away;
            default -> away * (0.55f + 0.45f * away); // the wave slows down towards the edge
        };
        return (age - start * wide) / (how == THIN ? keep * 0.4f : keep);
    }

    private void draw(WorldFx fx, Circle circle, float t) {
        int mode = circle.mode;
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
        if (mode == BLOCKS) {
            if (sparks.get() && far < 24 && t < 1) {
                float out = Math.min(1, t * 1.6f);
                sparks(fx, circle, t, circle.blockStyle == COLLAPSE ? 1.1f - out : out, first, other, rainbow);
            }
            fx.fade = 1;
            return;
        }
        float reach = circle.size / 0.84f;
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
        float r = circle.size * grow;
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
        int count = Math.round(10 + circle.size * 6);
        for (int i = 0; i < count; i++) {
            int seed = circle.seed * 131 + i * 7;
            float a = WorldFx.TAU * WorldFx.hash(seed), speed = WorldFx.hash(seed + 1);
            float r = circle.size * grow * (0.72f + 0.34f * speed);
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
