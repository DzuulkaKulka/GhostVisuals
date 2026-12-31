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
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Something on the head that follows it: a cone hat, a halo, a propeller, a crown and more. */
public final class Hats extends Module {
    private static final int GLASS = 0, STRAW = 1, NEON = 2, GALAXY = 3;
    private static final int STRAW_COLOR = 0xE8C584;
    private static final int CHINA = 0, HALO = 1, PROPELLER = 2, CROWN = 3, WIZARD = 4, SATURN = 5, STARS = 6, CIRCLE = 7,
            FLAMES = 8, CLOUD = 9, EARS = 10;
    /** Colours that suit each hat, used while the colour is on automatic; 0 is the colour of the client. */
    private static final int[] FIRST = {0, 0xFFD966, 0xFF4B4B, 0xFFC53D, 0x6B3FD6, 0xFFB56B, 0xFFE066, 0, 0xFF7A1F, 0xAEB9CC, 0x3A3A46};
    private static final int[] SECOND = {0, 0xFFF3C4, 0x3D8BFF, 0xE0365C, 0xFFD54A, 0x9FD0FF, 0xFFFFFF, 0, 0xFFD23F, 0xFFE45C, 0xFF9EC4};

    public static final String[] NAMES = {"China hat", "Halo", "Propeller", "Crown", "Wizard hat",
            "Saturn", "Stars", "Magic circle", "Flames", "Storm cloud", "Cat ears"};

    private final ModeSetting hat = add(new ModeSetting("Hat", NAMES, CHINA).showWhen(() -> false));
    private final ModeSetting style = add(new ModeSetting("Style", new String[]{"Glass", "Straw", "Neon", "Galaxy"}, GLASS).showWhen(this::cone));
    private final ColorSetting color = add(new ColorSetting("Color"));
    private final ColorSetting second = add(new ColorSetting("Second color").showWhen(() -> !straw()));
    private final NumberSetting radius = add(new NumberSetting("Width", 0.62f, 0.35f, 1.1f, 0.01f).asPercent().showWhen(this::cone));
    private final NumberSetting height = add(new NumberSetting("Height", 0.28f, 0.08f, 0.6f, 0.01f).asPercent().showWhen(this::cone));
    private final NumberSetting size = add(new NumberSetting("Hat size", 1f, 0.6f, 1.6f, 0.1f, "x").asPercent(1f).showWhen(() -> !cone()));
    private final NumberSetting opacity = add(new NumberSetting("Opacity", 0.55f, 0.15f, 1f, 0.05f).asPercent().showWhen(() -> cone() && !straw()));
    private final BooleanSetting sparks = add(new BooleanSetting("Sparks", true).showWhen(() -> !straw()));
    private final BooleanSetting others = add(new BooleanSetting("On other players", false));

    private boolean cone() {
        return hat.getIndex() == CHINA;
    }

    private boolean straw() {
        return cone() && style.getIndex() == STRAW;
    }

    public Hats() {
        super("Hats", "A cone hat, halo, propeller, crown and more on your head (seen in third person)", Category.VISUALS);
        LevelRenderEvents.COLLECT_SUBMITS.register(this::render);
    }

    /** The hats are picked on the Cosmetics page; this module only does the work. */
    @Override
    public boolean isListed() {
        return false;
    }

    @Override
    public boolean isQuiet() {
        return true;
    }

    /** The number of the hat on your head, or -1. */
    public int worn() {
        return isEnabled() ? hat.getIndex() : -1;
    }

    /** Puts the hat on; -1 takes it off. */
    public void wear(int item) {
        if (item >= 0) hat.setIndex(item);
        setEnabled(item >= 0);
    }

    public static String picture(int item) {
        return "hats/" + NAMES[item].toLowerCase(java.util.Locale.ROOT).replace(' ', '_');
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

        /** A point of a circle around the head. */
        Vector3f around(float a, float r, float y) {
            return put((float) Math.cos(a) * r, y, (float) Math.sin(a) * r);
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
        if (!cone()) {
            other(ctx, player, head, neck, armour, partial);
            return;
        }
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

    // ---- the other hats: measured from the neck, the top of the head is at 0.38 ----

    /** What a hat is drawn with. */
    private record Look(Head head, float top, float s, int first, int other, boolean rainbow, double time, float lit, float move, int seed, float half) {
        int blend(float by) {
            return WorldFx.mix(first, other, by);
        }

        int shade(int rgb) {
            return WorldFx.mix(0x000000, rgb, lit);
        }

        Vector3f at(float x, float y, float z) {
            return head.put(x * s, top + y * s, z * s);
        }

        /** How far the head reaches this way: a square with round corners, so no corner of the head or helmet sticks out. */
        float fit(float a) {
            return half / (float) Math.pow(Math.pow(Math.abs(Math.cos(a)), 8) + Math.pow(Math.abs(Math.sin(a)), 8), 0.125);
        }

        Vector3f around(float a, float r, float y) {
            return head.around(a, r * s, top + y * s);
        }
    }

    private static float light(float value) {
        return Math.max(0, Math.min(1, value));
    }

    private void other(LevelRenderContext ctx, Player player, Head head, Vector3f neck, float armour, float partial) {
        int kind = hat.getIndex();
        double time = WorldFx.seconds() + player.getId() * 0.37;
        int first = color.rgb(FIRST[kind] == 0 ? com.ghostvisuals.client.gui.Theme.highlight() : FIRST[kind], 0) & 0xFFFFFF;
        int other = second.isAuto() ? (color.isAuto() && SECOND[kind] != 0 ? SECOND[kind] : WorldFx.partner(first)) : second.rgb(first, 0.25f) & 0xFFFFFF;
        float move = Math.min(1, player.walkAnimation.speed(partial));
        Look l = new Look(head, 0.385f + armour, size.get(), first, other, color.get() == ColorSetting.RAINBOW, time,
                light(player), move, player.getId(), 0.3f + armour);
        boolean near = neck.lengthSquared() < 24 * 24;
        WorldFx.submitAbove(ctx, fx -> {
            fx.at.set(neck);
            fx.second(other);
            switch (kind) {
                case HALO -> halo(fx, l);
                case PROPELLER -> propeller(fx, l, spin(player, move));
                case CROWN -> crown(fx, l);
                case WIZARD -> wizard(fx, l);
                case SATURN -> saturn(fx, l);
                case STARS -> stars(fx, l);
                case CIRCLE -> circle(fx, l);
                case FLAMES -> flames(fx, l);
                case CLOUD -> cloud(fx, l);
                case EARS -> ears(fx, l, player);
                default -> { }
            }
            if (sparks.get() && near && kind != FLAMES && kind != CLOUD) dust(fx, l, kind);
        });
    }

    private int hue(Look l, float u, float by) {
        return l.rainbow ? WorldFx.color(color, u) : l.blend(by);
    }

    /** Lights drifting off the hat. */
    private void dust(WorldFx fx, Look l, int kind) {
        float wide = kind == WIZARD ? 0.42f : kind == SATURN ? 0.5f : 0.36f, y = kind == HALO || kind == SATURN || kind == CIRCLE ? 0.18f : 0.1f;
        for (int i = 0; i < 9; i++) {
            double cycle = l.time * (0.3 + 0.2 * WorldFx.hash(i * 5)) + WorldFx.hash(i * 5 + 1);
            float t = WorldFx.turn(cycle);
            int seed = i * 97 + (int) Math.floor(cycle) * 13 + l.seed;
            Vector3f p = l.around(WorldFx.TAU * (WorldFx.hash(seed) + t * 0.1f), wide * (0.8f + 0.4f * WorldFx.hash(seed + 1)), y).add(0, 0.3f * t * (i % 2 == 0 ? 1 : -0.6f) * l.s, 0);
            float alpha = Math.min(1, t * 6) * (1 - t);
            if (i % 3 == 0) fx.star(p, 0.06f * l.s, alpha, hue(l, WorldFx.hash(seed), 0.3f));
            else fx.ball(p, 0.026f * l.s, 1, alpha, hue(l, WorldFx.hash(seed), 1));
        }
    }

    /** A thick ring of light floating over the head. */
    private void halo(WorldFx fx, Look l) {
        int n = 64;
        float y = 0.2f + 0.018f * (float) Math.sin(l.time * 1.9), r = 0.33f;
        Vector3f[] ring = new Vector3f[n + 1];
        float[] wide = new float[n + 1], thin = new float[n + 1], alpha = new float[n + 1], full = new float[n + 1];
        int[] rgb = new int[n + 1], hot = new int[n + 1];
        for (int i = 0; i <= n; i++) {
            float u = i / (float) n, a = WorldFx.TAU * (i % n) / n;
            float run = (float) Math.pow(0.5 + 0.5 * Math.cos(WorldFx.TAU * (u - l.time * 0.25)), 5);
            ring[i] = l.around(a, r, y + 0.012f * (float) Math.sin(a * 2 + l.time * 2));
            wide[i] = (0.105f + 0.03f * run) * l.s;
            thin[i] = (0.042f + 0.008f * run) * l.s;
            alpha[i] = 0.32f + 0.3f * run;
            full[i] = 1;
            rgb[i] = hue(l, u, 0.15f);
            hot[i] = WorldFx.mix(hue(l, u, run), 0xFFFFFF, 0.06f + 0.34f * run);
        }
        fx.ribbon(ring, wide, alpha, rgb, 0.05f, 0.2f);
        fx.ribbon(ring, thin, full, hot, 0.72f, 0.16f);
        fx.shape(WorldFx.CIRCLE, 0.9f, WorldFx.turn(l.time * 0.1), 0.9f);
    }

    private final java.util.Map<Integer, double[]> spins = new java.util.HashMap<>();

    /** The propeller keeps its own angle, so it speeds up and slows down without jumping. */
    private float spin(Player player, float move) {
        if (spins.size() > 200) spins.clear();
        double now = WorldFx.seconds();
        double[] state = spins.computeIfAbsent(player.getId(), id -> new double[]{0, now, 3});
        double step = Math.max(0, Math.min(0.1, now - state[1]));
        double wanted = 3 + 16 * move + (player.onGround() ? 0 : 14);
        state[1] = now;
        state[2] += (wanted - state[2]) * Math.min(1, step * 3);
        state[0] = (state[0] + state[2] * step) % WorldFx.TAU;
        return (float) state[0];
    }

    /** A cap of coloured panels with two blades that go faster the faster you run. */
    private void propeller(WorldFx fx, Look l, float turn) {
        int rows = 6, around = 32;
        Vector3f[][] dome = new Vector3f[rows + 1][around + 1];
        for (int row = 0; row <= rows; row++) {
            double up = Math.PI / 2 * row / rows;
            for (int i = 0; i <= around; i++) {
                float a = WorldFx.TAU * (i % around) / around;
                float round = (float) Math.sin(up);
                dome[row][i] = l.around(a, Mth.lerp(round, l.fit(a), l.half()) * (float) Math.pow(Math.max(0, Math.cos(up)), 0.62) + 0.004f, -0.1f + 0.22f * round);
            }
        }
        FxShapes.shell(fx, dome, 1, false, i -> l.shade(l.rainbow ? WorldFx.color(color, i / 4 / 8f) : i / 4 % 2 == 0 ? l.first : l.other));
        // the visor in front
        Vector3f[][] visor = new Vector3f[2][13];
        for (int i = 0; i <= 12; i++) {
            float a = (float) Math.PI * (0.14f + 0.72f * i / 12);
            visor[0][i] = l.around(a, l.fit(a) - 0.01f, -0.085f);
            visor[1][i] = l.at((float) Math.cos(a) * 0.36f, -0.1f, (float) Math.sin(a) * 0.52f);
        }
        FxShapes.shell(fx, visor, 1, true, row -> l.shade(l.first));
        FxShapes.line(fx, new Vector3f[]{l.at(0, 0.11f, 0), l.at(0, 0.22f, 0)}, 0.02f * l.s, 1, 0.9f, 0.1f, i -> l.shade(0xD8DCE6));
        float hub = 0.22f;
        for (int blade = 0; blade < 2; blade++) {
            int n = 9;
            Vector3f[][] wing = new Vector3f[n + 1][2];
            float a = turn + blade * (float) Math.PI;
            for (int i = 0; i <= n; i++) {
                float u = i / (float) n, r = 0.02f + 0.33f * u;
                float half = 0.062f * (float) Math.sqrt(Math.max(0, Math.sin(Math.PI * Math.min(1, 0.06f + u * 0.92f)))) ;
                for (int side = 0; side < 2; side++) {
                    float off = side == 0 ? -half : half;
                    wing[i][side] = l.at((float) (Math.cos(a) * r - Math.sin(a) * off), hub + (side == 0 ? -0.02f : 0.02f),
                            (float) (Math.sin(a) * r + Math.cos(a) * off));
                }
            }
            int tone = blade == 0 ? l.first : l.other;
            FxShapes.shell(fx, wing, 1, true, row -> l.shade(tone));
        }
        // the blur the blades leave behind
        for (int blade = 0; blade < 2; blade++) {
            Vector3f[] trace = new Vector3f[14];
            float[] w = new float[14], o = new float[14];
            int[] c = new int[14];
            for (int i = 0; i < 14; i++) {
                float u = i / 13f;
                trace[i] = l.around(turn + blade * (float) Math.PI - u * 2.2f, 0.34f, hub);
                w[i] = 0.05f * l.s * (1 - u);
                o[i] = (0.25f + 0.6f * l.move) * (1 - u);
                c[i] = blade == 0 ? l.first : l.other;
            }
            fx.ribbon(trace, w, o, c, 0.2f, 0.4f);
        }
        FxShapes.ball(fx, l.at(0, hub + 0.012f, 0), 0.034f * l.s, 5, 10, 1, row -> l.shade(0xF2F4FA));
        fx.second(l.other);
    }

    private void crown(WorldFx fx, Look l) {
        int points = 7, per = 6, around = points * per;
        Vector3f[][] band = new Vector3f[3][around + 1];
        for (int i = 0; i <= around; i++) {
            float a = WorldFx.TAU * (i % around) / around, saw = Math.abs((i % per) / (float) per - 0.5f) * 2; // 1 between points at 0
            float tip = saw * saw;
            float wide = l.fit(a);
            band[0][i] = l.around(a, wide, -0.07f);
            band[1][i] = l.around(a, wide + 0.01f, 0.03f);
            band[2][i] = l.around(a, wide + 0.035f + 0.02f * tip, 0.045f + 0.15f * tip);
        }
        FxShapes.shell(fx, band, 1, false, i -> l.shade(l.rainbow ? WorldFx.color(color, i / (float) around) : l.first));
        for (float y : new float[]{-0.062f, 0.028f}) {
            Vector3f[] rim = new Vector3f[around + 1];
            for (int i = 0; i <= around; i++) {
                float a = WorldFx.TAU * (i % around) / around;
                rim[i] = l.around(a, l.fit(a) + 0.012f, y);
            }
            FxShapes.line(fx, rim, 0.017f * l.s, 1, 0.75f, 0.25f, i -> l.shade(WorldFx.mix(l.first, 0xFFFFFF, 0.35f)));
        }
        for (int i = 0; i < points; i++) {
            float a = WorldFx.TAU * i / points;
            FxShapes.ball(fx, l.around(a, l.fit(a) + 0.057f, 0.205f), 0.026f * l.s, 5, 10, 1, row -> l.shade(WorldFx.mix(l.first, 0xFFFFFF, 0.4f)));
            float b = a + WorldFx.TAU / points / 2;
            Vector3f gem = l.around(b, l.fit(b) + 0.018f, -0.018f);
            FxShapes.ball(fx, gem, 0.03f * l.s, 5, 8, 1, row -> i(l, row));
            float glint = (float) Math.pow(0.5 + 0.5 * Math.sin(l.time * 1.7 + i * 2.4), 10);
            fx.star(gem, 0.13f * l.s, glint, 0xFFFFFF);
        }
        fx.second(l.other);
    }

    private static int i(Look l, int row) {
        return WorldFx.mix(l.other, 0xFFFFFF, row < 2 ? 0.4f : 0);
    }

    /** A tall bent hat with a wide brim, a buckle band and stars on the cloth. */
    private void wizard(WorldFx fx, Look l) {
        int rows = 9, around = 28;
        float sway = (float) Math.sin(l.time * 1.6) * 0.03f + l.move * 0.05f;
        Vector3f[][] cone = new Vector3f[rows + 1][around + 1];
        Vector3f tip = null;
        for (int row = 0; row <= rows; row++) {
            float u = row / (float) rows, slim = (float) Math.pow(1 - Math.max(0, u - 0.112f) / 0.888f, 0.85f);
            float bend = u * u * (-0.2f - sway), side = u * u * u * 0.13f, y = -0.07f + 0.62f * u - 0.07f * u * u * u;
            for (int i = 0; i <= around; i++) {
                float a = WorldFx.TAU * (i % around) / around, fold = 1 + 0.05f * (float) Math.sin(row * 2.4f + a * 2) * (1 - u) * Math.min(1, row),
                        r = Mth.lerp(Math.min(1, u * 3), l.fit(a), l.half()) * slim + 0.004f;
                cone[row][i] = l.at((float) Math.cos(a) * r * fold + side, y, (float) Math.sin(a) * r * fold + bend);
            }
            if (row == rows) tip = l.at(side, y, bend);
        }
        Vector3f[][] brim = new Vector3f[4][around + 1];
        for (int row = 0; row < 4; row++) {
            float u = row / 3f;
            for (int i = 0; i <= around; i++) {
                float a = WorldFx.TAU * (i % around) / around;
                brim[row][i] = l.around(a, Mth.lerp(u, l.fit(a) - 0.01f, l.half() + 0.3f), -0.07f + 0.035f * u * (float) Math.sin(a * 2 + 0.6f) - 0.03f * u);
            }
        }
        FxShapes.shell(fx, brim, 1, true, row -> l.shade(row == 2 ? WorldFx.mix(l.first, 0, 0.25f) : l.first));
        FxShapes.shell(fx, cone, 1, true, row -> l.shade(row == 0 ? l.other : WorldFx.mix(l.first, 0, row % 2 == 0 ? 0.08f : 0)));
        Vector3f x = l.head.put(1, 0, 0), y = l.head.put(0, 1, 0);
        for (int i = 0; i < 9; i++) {
            float u = 0.24f + 0.075f * i, a = i * 2.4f;
            int row = Math.min(rows - 1, (int) (u * rows));
            Vector3f p = cone[row][Math.floorMod(Math.round(a / WorldFx.TAU * around), around)];
            Vector3f middle = l.at(0, (-0.07f + 0.62f * u), u * u * -0.2f);
            Vector3f out = new Vector3f(p).sub(middle);
            if (out.dot(new Vector3f(fx.at).add(p)) > 0) continue; // on the far side
            fx.star(new Vector3f(p).add(out.normalize().mul(0.012f)), (0.075f - 0.004f * i) * l.s, 0.6f + 0.4f * (float) Math.sin(l.time * 3 + i * 1.7), l.other);
        }
        // a star at the tip of the hat
        FxShapes.star(fx, new Vector3f(tip).add(l.head.put(0, 0.03f * l.s, 0)), x, y, 0.062f * l.s, 1, l.other);
        fx.second(l.other);
    }

    /** A small planet over the head with its rings and a moon. */
    private void saturn(WorldFx fx, Look l) {
        float y = 0.24f + 0.02f * (float) Math.sin(l.time * 1.4), r = 0.135f;
        Vector3f middle = l.at(0, y, 0);
        Quaternionf tilt = new Quaternionf().rotationXYZ(0.38f, (float) (l.time * 0.35 % WorldFx.TAU), 0.2f);
        int n = 60;
        // the rings behind the planet first, then the planet, then the part in front
        for (int half = 0; half < 2; half++) {
            if (half == 1) {
                fx.ball(middle, r * 2.6f * l.s, 0, 0.5f, l.first);
                FxShapes.ball(fx, middle, r * l.s, 12, 24, 1, row -> {
                    float stripe = 0.5f + 0.5f * (float) Math.sin(row * 1.9f + 0.6f);
                    return l.rainbow ? WorldFx.color(color, row / 12f) : WorldFx.mix(l.first, WorldFx.mix(l.first, 0x5A2A10, 0.45f), stripe);
                });
            }
            for (int ring = 0; ring < 3; ring++) {
                float inner = ring == 0 ? 0.185f : ring == 1 ? 0.238f : 0.292f, outer = ring == 0 ? 0.232f : ring == 1 ? 0.28f : 0.3f;
                int tone = ring == 0 ? l.blend(0.55f) : ring == 1 ? l.other : WorldFx.mix(l.other, 0xFFFFFF, 0.4f);
                for (int i = 0; i < n; i++) {
                    float a = WorldFx.TAU * i / n, b = WorldFx.TAU * (i + 1) / n;
                    Vector3f mid = tilt.transform(new Vector3f((float) Math.cos(a), 0, (float) Math.sin(a)));
                    boolean front = l.head.turn.transform(new Vector3f(mid)).dot(new Vector3f(fx.at).add(middle)) < 0;
                    if (front != (half == 1)) continue;
                    fx.shape(FxShapes.SOLID, ring == 0 ? 0.55f : 0.8f, 0, 0.72f + 0.2f * (float) Math.sin(a * 3 + l.time));
                    int rgb = l.rainbow ? WorldFx.color(color, i / (float) n + ring * 0.1f) : tone;
                    ringPoint(fx, l, tilt, a, inner, y, rgb);
                    ringPoint(fx, l, tilt, b, inner, y, rgb);
                    ringPoint(fx, l, tilt, b, outer, y, rgb);
                    ringPoint(fx, l, tilt, a, outer, y, rgb);
                }
            }
        }
        float moon = (float) (l.time * 1.3 % WorldFx.TAU);
        Vector3f p = new Vector3f((float) Math.cos(moon) * 0.37f, 0.03f, (float) Math.sin(moon) * 0.37f);
        Vector3f at = l.at(p.x, y + p.y, p.z);
        FxShapes.ball(fx, at, 0.03f * l.s, 6, 12, 1, row -> 0xE8ECF5);
        fx.second(l.other);
    }

    private static void ringPoint(WorldFx fx, Look l, Quaternionf tilt, float a, float r, float y, int rgb) {
        Vector3f p = tilt.transform(new Vector3f((float) Math.cos(a) * r, 0, (float) Math.sin(a) * r));
        fx.vertex(l.at(p.x, y + p.y, p.z), 0, 0, 1, rgb);
    }

    /** Stars circling the head like after a hard knock. */
    private void stars(WorldFx fx, Look l) {
        int count = 5;
        for (int i = 0; i < count; i++) {
            float a = (float) (l.time * 2.1 % WorldFx.TAU) + WorldFx.TAU * i / count;
            float y = 0.14f + 0.045f * (float) Math.sin(l.time * 3 + i * 2.5), r = 0.36f;
            Vector3f[] tail = new Vector3f[12];
            float[] w = new float[12], o = new float[12];
            int[] c = new int[12];
            int rgb = hue(l, i / (float) count, i % 2);
            for (int k = 0; k < 12; k++) {
                float u = k / 11f;
                tail[k] = l.around(a - u * 0.85f, r, y);
                w[k] = 0.045f * l.s * (1 - u);
                o[k] = 0.7f * (1 - u);
                c[k] = rgb;
            }
            fx.ribbon(tail, w, o, c, 0.2f, 0.5f);
            float turn = (float) (l.time * 2.6 + i);
            Vector3f x = l.head.put((float) Math.cos(turn), 0, (float) Math.sin(turn)), up = l.head.put(0, 1, 0);
            FxShapes.star(fx, l.around(a, r, y), x, up, 0.082f * l.s, 1, rgb);
            fx.second(l.other);
        }
    }

    private void circle(WorldFx fx, Look l) {
        for (int layer = 0; layer < 2; layer++) {
            float y = layer == 0 ? 0.16f + 0.015f * (float) Math.sin(l.time * 1.7) : 0.29f + 0.02f * (float) Math.sin(l.time * 1.7 + 1);
            float half = layer == 0 ? 0.56f : 0.27f;
            fx.shape((layer == 0 ? WorldFx.RUNE : WorldFx.CIRCLE + 1) + (l.rainbow ? 100 : 0), 1, WorldFx.turn(l.time * (layer == 0 ? 0.07 : -0.16)), 0);
            fx.vertex(l.at(-half, y, -half), -1, -1, 1, l.first);
            fx.vertex(l.at(-half, y, half), -1, 1, 1, l.first);
            fx.vertex(l.at(half, y, half), 1, 1, 1, l.first);
            fx.vertex(l.at(half, y, -half), 1, -1, 1, l.first);
        }
        for (int i = 0; i < 3; i++) {
            float a = (float) (l.time * 0.9 % WorldFx.TAU) + WorldFx.TAU * i / 3;
            fx.ball(l.around(a, 0.47f, 0.16f), 0.05f * l.s, 1, 0.95f, hue(l, i / 3f, 0.5f));
        }
    }

    /** Tongues of fire licking up from the top of the head. */
    private void flames(WorldFx fx, Look l) {
        for (int layer = 0; layer < 2; layer++) {
            int count = layer == 0 ? 13 : 9;
            for (int i = 0; i < count; i++) {
                float a = WorldFx.TAU * i / count + layer * 0.3f, r = layer == 0 ? 0.24f : 0.13f;
                float flick = 0.72f + 0.28f * (float) Math.sin(l.time * (7 + 3 * WorldFx.hash(i + layer * 40)) + i * 2.1);
                float tall = (layer == 0 ? 0.24f : 0.36f) * flick * (0.8f + 0.4f * WorldFx.hash(i * 3 + layer));
                int n = 8;
                Vector3f[] p = new Vector3f[n];
                float[] w = new float[n], o = new float[n];
                int[] c = new int[n];
                Vector3f root = l.around(a, r, -0.05f);
                for (int k = 0; k < n; k++) {
                    float u = k / (n - 1f), wave = (float) Math.sin(l.time * 6 + i * 1.7 - u * 4) * 0.045f * u;
                    // fire always rises to the sky, also when the head is bent
                    p[k] = new Vector3f(root).add(l.head.put(wave * l.s, 0, (wave - 0.1f * l.move * u) * l.s)).add(0, tall * u * l.s, 0);
                    w[k] = (0.105f * (float) Math.sin(Math.PI * (0.22f + 0.78f * u)) + 0.004f) * l.s;
                    o[k] = 0.95f * (1 - u * u);
                    c[k] = l.rainbow ? WorldFx.color(color, i / (float) count + u * 0.2f) : WorldFx.mix(l.other, l.first, u * 1.5f);
                }
                fx.ribbon(p, w, o, c, 0.34f, 0.2f);
            }
        }
        if (!sparks.get()) return;
        for (int i = 0; i < 12; i++) {
            double cycle = l.time * (0.7 + 0.5 * WorldFx.hash(i * 5)) + WorldFx.hash(i * 5 + 1);
            float t = WorldFx.turn(cycle);
            int seed = i * 97 + (int) Math.floor(cycle) * 13 + l.seed;
            Vector3f p = l.around(WorldFx.TAU * WorldFx.hash(seed), 0.22f * WorldFx.hash(seed + 1), 0.12f)
                    .add((float) Math.sin(t * 7 + i) * 0.05f * l.s, 0.62f * t * l.s, 0);
            fx.ball(p, 0.022f * l.s * (1.2f - t), 1, Math.min(1, t * 8) * (1 - t), l.blend(1 - t));
        }
    }

    /** A little cloud of its own, with rain and now and then a flash. */
    private void cloud(WorldFx fx, Look l) {
        float bob = 0.015f * (float) Math.sin(l.time * 1.3), base = 0.36f + bob;
        double slot = l.time / 2.3;
        float inside = WorldFx.turn(slot) * 2.3f;
        int seed = (int) Math.floor(slot) * 31 + l.seed;
        float flash = inside < 0.34f ? (inside < 0.09f || inside > 0.15f ? 1 - inside / 0.34f : 0.15f) : 0;
        if (sparks.get()) {
            for (int i = 0; i < 16; i++) {
                double cycle = l.time * 1.7 + WorldFx.hash(i * 5 + 1);
                float t = WorldFx.turn(cycle);
                int drop = i * 97 + (int) Math.floor(cycle) * 13;
                float a = WorldFx.TAU * WorldFx.hash(drop), r = 0.3f * (float) Math.sqrt(WorldFx.hash(drop + 1));
                Vector3f p = l.around(a, r, base - 0.06f).add(0, -0.5f * t * l.s, 0);
                Vector3f q = new Vector3f(p).add(0, 0.075f * l.s, 0);
                FxShapes.streak(fx, q, p, 0.013f * l.s, 0.85f * (1 - t * t), 0x9CC8FF);
            }
        }
        if (flash > 0) {
            Vector3f from = l.at((WorldFx.hash(seed) - 0.5f) * 0.25f, base - 0.05f, (WorldFx.hash(seed + 1) - 0.5f) * 0.2f);
            Vector3f to = new Vector3f(from).add((WorldFx.hash(seed + 2) - 0.5f) * 0.25f * l.s, -0.36f * l.s, (WorldFx.hash(seed + 3) - 0.5f) * 0.25f * l.s);
            FxShapes.line(fx, FxShapes.bolt(from, to, 7, 0.14f * l.s, seed), 0.06f * l.s, flash, 0.22f, 0.9f, i -> l.other);
        }
        float[][] puffs = {{0, 0.06f, 0, 0.17f}, {0.18f, 0.02f, 0.03f, 0.13f}, {-0.19f, 0.02f, -0.02f, 0.135f}, {0.06f, 0.015f, 0.14f, 0.12f},
                {-0.07f, 0.015f, -0.14f, 0.12f}, {0.3f, -0.015f, -0.01f, 0.085f}, {-0.3f, -0.015f, 0.02f, 0.09f}, {-0.1f, 0.03f, 0.12f, 0.12f}, {0.11f, 0.03f, -0.12f, 0.12f}};
        Integer[] order = new Integer[puffs.length];
        Vector3f[] at = new Vector3f[puffs.length];
        for (int i = 0; i < puffs.length; i++) {
            order[i] = i;
            at[i] = l.at(puffs[i][0], base + puffs[i][1] + 0.008f * (float) Math.sin(l.time * 1.8 + i * 2), puffs[i][2]);
        }
        // far ones first, so the near ones lie over them
        java.util.Arrays.sort(order, java.util.Comparator.comparingDouble(i -> -new Vector3f(fx.at).add(at[i]).lengthSquared()));
        int rows = fx.at.lengthSquared() > 12 * 12 ? 9 : 16;
        for (int i : order) {
            FxShapes.ball(fx, at[i], puffs[i][3] * l.s, rows, rows * 2, 1, row -> {
                int shade = WorldFx.mix(l.first, 0x4A5368, 0.6f * row / rows);
                return WorldFx.mix(l.shade(shade), WorldFx.mix(l.other, 0xFFFFFF, 0.5f), flash * 0.7f);
            });
        }
        fx.second(l.other);
        if (flash > 0) fx.ball(l.at(0, base, 0), 0.75f * l.s, 0, flash * 0.7f, l.other);
    }

    /** Ears that twitch from time to time. */
    private void ears(WorldFx fx, Look l, Player player) {
        for (int side = -1; side <= 1; side += 2) {
            double slot = l.time / 3.1 + side * 0.17;
            float inside = WorldFx.turn(slot) * 3.1f;
            float twitch = inside < 0.4f ? (float) (Math.sin(inside * 40) * (1 - inside / 0.4f)) * 0.16f : 0;
            float lean = side * -(0.2f + 0.08f * l.move) + twitch * side, cos = (float) Math.cos(lean), sin = (float) Math.sin(lean);
            float x0 = side * 0.155f;
            int around = 18, rows = 6;
            Vector3f[][] ear = new Vector3f[rows + 1][around + 1];
            for (int row = 0; row <= rows; row++) {
                float u = row / (float) rows, wide = 0.105f * (float) Math.pow(1 - u, 0.72f) + 0.003f, y = 0.235f * u;
                for (int i = 0; i <= around; i++) {
                    float a = WorldFx.TAU * (i % around) / around, x = (float) Math.cos(a) * wide, z = (float) Math.sin(a) * wide * 0.5f;
                    ear[row][i] = l.at(x0 + x * cos - y * sin, -0.02f + x * sin + y * cos, z - 0.02f);
                }
            }
            FxShapes.shell(fx, ear, 1, true, row -> l.shade(l.rainbow ? WorldFx.color(color, row / 8f) : WorldFx.mix(l.first, 0xFFFFFF, 0.04f * row)));
            // the soft inside, only in sight from the front
            Vector3f nose = l.head.put(0, 0, 1);
            Vector3f middle = l.at(x0, 0.08f, 0.04f);
            if (nose.dot(new Vector3f(fx.at).add(middle)) > 0) continue;
            Vector3f[] tri = new Vector3f[3];
            float[][] shape = {{-0.058f, 0.02f, 0.05f}, {0.058f, 0.02f, 0.05f}, {0, 0.172f, 0.03f}};
            for (int k = 0; k < 3; k++) {
                tri[k] = l.at(x0 + shape[k][0] * cos - shape[k][1] * sin, -0.02f + shape[k][0] * sin + shape[k][1] * cos, shape[k][2]);
            }
            fx.shape(FxShapes.SOLID, 1, 0, 0.75f);
            int pink = l.shade(l.other);
            fx.vertex(tri[2], 0, 1, 1, pink);
            fx.vertex(tri[0], 0, 0, 1, pink);
            fx.vertex(tri[1], 1, 0, 1, pink);
            fx.vertex(tri[2], 0, 1, 1, pink);
        }
        // the band holding them
        Vector3f[] band = new Vector3f[15];
        for (int i = 0; i < 15; i++) {
            float a = (float) Math.PI * (0.08f + 0.84f * i / 14);
            band[i] = l.at((float) Math.cos(a) * 0.29f, -0.13f + 0.145f * (float) Math.sin(a), -0.02f);
        }
        FxShapes.line(fx, band, 0.022f * l.s, 1, 0.85f, 0.05f, i -> l.shade(l.first));
        fx.second(l.other);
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
