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
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** Something left behind you while you move. */
public final class Trails extends Module {
    private static final int RIBBON = 0, DOUBLE = 1, GLOW = 2, SPARKS = 3, CUBES = 4;
    private final ModeSetting style = add(new ModeSetting("Style",
            new String[]{"Ribbon", "Double lines", "Glow", "Sparks", "Cubes"}, RIBBON));
    private final ColorSetting color = add(new ColorSetting("Color"));
    private final NumberSetting length = add(new NumberSetting("Length", 0.8f, 0.2f, 3f, 0.1f, "s"));
    private final BooleanSetting firstPerson = add(new BooleanSetting("In first person", true));

    private record Point(Vec3 at, long time, int seed) {}

    private final List<Point> points = new ArrayList<>();
    private int counter;

    public Trails() {
        super("Trails", "A trail behind you while you move", Category.VISUALS);
        LevelRenderEvents.COLLECT_SUBMITS.register(this::render);
    }

    @Override
    protected void onDisable() {
        points.clear();
    }

    private void render(LevelRenderContext ctx) {
        if (!isEnabled()) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            points.clear();
            return;
        }
        long now = System.currentTimeMillis();
        long life = (long) (length.get() * 1000);
        points.removeIf(p -> now - p.time > life);
        Vec3 feet = player.getPosition(mc.getDeltaTracker().getGameTimeDeltaPartialTick(false));
        if (!points.isEmpty() && points.getLast().at.distanceToSqr(feet) > 36) points.clear(); // teleport
        if (points.isEmpty() || points.getLast().at.distanceToSqr(feet) > 0.01) points.add(new Point(feet, now, counter++));
        if (points.size() < 2 || player.isInvisible()) return;
        boolean near = mc.options.getCameraType().isFirstPerson();
        if (near && !firstPerson.get()) return;

        int mode = style.getIndex();
        List<Point> copy = List.copyOf(points);
        float body = player.getBbHeight();
        net.minecraft.resources.Identifier texture = mode == GLOW || mode == SPARKS ? WorldDraw.GLOW : WorldDraw.WHITE;
        WorldDraw.submit(ctx, texture, (m, vc) -> {
            for (int i = 1; i < copy.size(); i++) {
                Point a = copy.get(i - 1), b = copy.get(i);
                float fade = 1f - (now - b.time) / (float) life;
                float fadeA = 1f - (now - a.time) / (float) life;
                if (fade <= 0) continue;
                // keep the camera clear in first person
                if (near && b.at.distanceToSqr(feet) < 0.8) continue;
                int c = WorldDraw.color(color, a.seed * 0.012f);
                Vector3f pa = WorldDraw.relative(a.at), pb = WorldDraw.relative(b.at);
                switch (mode) {
                    case RIBBON -> {
                        Vector3f ha = new Vector3f(pa).add(0, body * 0.75f, 0), hb = new Vector3f(pb).add(0, body * 0.75f, 0);
                        Vector3f la = new Vector3f(pa).add(0, 0.1f, 0), lb = new Vector3f(pb).add(0, 0.1f, 0);
                        float x = Math.max(0, fadeA) * 0.55f, y = fade * 0.55f;
                        WorldDraw.quad(vc, m, la, ha, hb, lb, WorldDraw.argb(x, c), WorldDraw.argb(y, c));
                        WorldDraw.quad(vc, m, lb, hb, ha, la, WorldDraw.argb(y, c), WorldDraw.argb(x, c));
                        WorldDraw.line(vc, m, ha, hb, 0.012f, WorldDraw.argb(fade, WorldDraw.mix(c, 0xFFFFFF, 0.5f)));
                        WorldDraw.line(vc, m, la, lb, 0.012f, WorldDraw.argb(fade, WorldDraw.mix(c, 0xFFFFFF, 0.5f)));
                    }
                    case DOUBLE -> {
                        for (float height : new float[]{0.25f, 1.15f}) {
                            Vector3f x = new Vector3f(pa).add(0, height, 0), y = new Vector3f(pb).add(0, height, 0);
                            WorldDraw.line(vc, m, x, y, 0.09f * fade, WorldDraw.argb(fade * 0.35f, c));
                            WorldDraw.line(vc, m, x, y, 0.025f * fade + 0.004f,
                                    WorldDraw.argb(fade, WorldDraw.mix(c, 0xFFFFFF, 0.6f)));
                        }
                    }
                    case GLOW -> {
                        for (int step = 0; step < 3; step++) {
                            Vector3f p = new Vector3f(pa).lerp(pb, step / 3f).add(0, body * 0.45f, 0);
                            WorldDraw.sprite(vc, m, p, 0.1f + 0.32f * fade, WorldDraw.argb(fade * 0.6f, c));
                        }
                    }
                    case SPARKS -> {
                        for (int k = 0; k < 3; k++) {
                            float s = b.seed * 12.9898f + k * 78.233f;
                            float age = 1f - fade;
                            Vector3f p = new Vector3f(pb).add((float) Math.sin(s) * (0.3f + age * 0.3f),
                                    body * (0.5f + 0.45f * (float) Math.sin(s * 1.7f)) - age * age * 0.8f,
                                    (float) Math.cos(s * 2.3f) * (0.3f + age * 0.3f));
                            WorldDraw.sprite(vc, m, p, 0.11f * fade, WorldDraw.argb(fade, c));
                            WorldDraw.sprite(vc, m, p, 0.04f * fade, WorldDraw.argb(fade, 0xFFFFFF));
                        }
                    }
                    case CUBES -> {
                        if (b.seed % 3 != 0) break;
                        float s = b.seed * 12.9898f;
                        Vector3f middle = new Vector3f(pb).add((float) Math.sin(s) * 0.25f,
                                body * (0.45f + 0.3f * (float) Math.sin(s * 1.7f)) + (1f - fade) * 0.5f,
                                (float) Math.cos(s) * 0.25f);
                        float r = 0.075f * fade, spin = (now - b.time) / 300f + s;
                        Vector3f[] q = new Vector3f[8];
                        for (int k = 0; k < 8; k++) {
                            q[k] = new Vector3f((k & 1) == 0 ? -r : r, (k & 2) == 0 ? -r : r, (k & 4) == 0 ? -r : r)
                                    .rotateX(spin * 0.7f).rotateY(spin).add(middle);
                        }
                        int[][] edges = {{0, 1}, {2, 3}, {4, 5}, {6, 7}, {0, 2}, {1, 3}, {4, 6}, {5, 7}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};
                        for (int[] e : edges) WorldDraw.line(vc, m, q[e[0]], q[e[1]], 0.007f, WorldDraw.argb(fade, c));
                    }
                    default -> { }
                }
            }
        });
    }
}
