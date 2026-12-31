package com.ghostvisuals.client.module.modules.visuals;

import com.ghostvisuals.client.gui.Theme;
import com.ghostvisuals.client.hud.EnemyTargets;
import com.ghostvisuals.client.module.Category;
import com.ghostvisuals.client.module.Module;
import com.ghostvisuals.client.module.setting.BooleanSetting;
import com.ghostvisuals.client.module.setting.ColorSetting;
import com.ghostvisuals.client.module.setting.ModeSetting;
import com.ghostvisuals.client.module.setting.NumberSetting;
import com.ghostvisuals.client.module.modules.player.HitSounds;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Something spinning around the players the Enemy HUD is showing. Only players in sight are marked. */
public class TargetEffects extends Module {

    private static final Identifier GLOW = texture("angel/glow.png");
    private static final Identifier COIN = texture("textures/target/coin.png");
    private static final int RINGS = 0, ORBITS = 1, LITECOIN = 2, SQUARES = 3, CRYSTALS = 4, SOULS = 5, MARKER = 6,
            HELIX = 7, RUNE = 8, LIGHTNING = 9, VORTEX = 10, NO_AURA = 11;
    private static final int MAX_TARGETS = 20;
    private static final float TAU = (float) (Math.PI * 2);
    private static final double FADE_IN = 0.3, FADE_OUT = 0.35, HIT = 0.55;

    private final ModeSetting mode = new ModeSetting("Mode",
            new String[]{"Rings", "Orbits", "Litecoin", "Squares", "Crystals", "Souls", "Marker",
                    "Helix", "Magic circle", "Lightning", "Vortex", "None"}, RINGS)
            .listed("None", "Rings", "Orbits", "Squares", "Crystals", "Souls", "Marker", "Helix", "Magic circle", "Lightning",
                    "Vortex", "Litecoin").lineAbove(1);
    private final ColorSetting tint = new ColorSetting("Color").showWhen(this::aura);
    private final ColorSetting second = new ColorSetting("Second color").showWhen(this::glowing);
    private final NumberSetting size = new NumberSetting("Size", 1f, 0.6f, 1.8f, 0.1f, "x").asPercent(1f).showWhen(this::aura);
    private final NumberSetting speed = new NumberSetting("Speed", 1f, 0.2f, 3f, 0.1f, "x").asPercent(1f).showWhen(this::aura);
    private final BooleanSetting ground = new BooleanSetting("Ground light", true).showWhen(this::glowing);
    private final BooleanSetting sparks = new BooleanSetting("Sparks", true).showWhen(this::glowing);
    private final BooleanSetting colorOnHit = new BooleanSetting("Color on hit", true).showWhen(this::aura);
    private final ColorSetting hitColor = new ColorSetting("Hit color").withAuto(0xFF3344).showWhen(() -> aura() && colorOnHit.get());
    private final BooleanSetting wave = new BooleanSetting("Wave on hit", true).showWhen(this::glowing);

    private final ModeSetting strike = new ModeSetting("Hit animation", HitAnimations.NAMES, HitAnimations.NONE);
    private final ColorSetting strikeColor = new ColorSetting("Animation color").showWhen(() -> strike.getIndex() != HitAnimations.NONE);
    private final NumberSetting strikeSize = new NumberSetting("Animation size", 1f, 0.6f, 1.8f, 0.1f, "x").asPercent(1f)
            .showWhen(() -> strike.getIndex() > HitAnimations.RECOLOR);
    private final NumberSetting strikeStrength = new NumberSetting("Color strength", 70, 0, 100, 5, "%").asPercent()
            .showWhen(() -> strike.getIndex() == HitAnimations.RECOLOR);
    private final HitAnimations animations = new HitAnimations();
    private static TargetEffects instance;

    public TargetEffects() {
        super("TargetEffects", "Rings, crystals, lightning and more around the player shown by Enemy HUD, and an animation when you hit someone", Category.VISUALS);
        add(mode);
        add(tint);
        add(second);
        add(size);
        add(speed);
        add(ground);
        add(sparks);
        add(colorOnHit);
        add(hitColor);
        add(wave);
        add(strike);
        add(strikeColor);
        add(strikeStrength);
        add(strikeSize);
        instance = this;
        LevelRenderEvents.COLLECT_SUBMITS.register(this::render);
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (level.isClientSide() && player == Minecraft.getInstance().player && entity instanceof LivingEntity living) struck(living);
            return InteractionResult.PASS;
        });
    }

    /** You have just hit something; called before the attack resets how charged it was. */
    public static void struck(LivingEntity target) {
        TargetEffects module = instance;
        if (module == null || !module.isEnabled() || module.strike.getIndex() == HitAnimations.NONE || target.isInvisible()) return;
        int rgb = module.strikeRgb();
        if (module.strike.getIndex() == HitAnimations.RECOLOR) {
            HitTint.paint(rgb, module.strikeStrength.get() / 100f);
            HitTint.strike(target);
            return;
        }
        boolean crit = HitSounds.kindOf(Minecraft.getInstance().player) == HitSounds.Kind.CRIT;
        module.animations.strike(target, module.strike.getIndex(), rgb, WorldFx.partner(rgb), crit);
    }

    /** On automatic the hearts are red and the rest takes the colour of the effect. */
    private int strikeRgb() {
        int own = strike.get().equals("Hearts") ? 0xFF3B5C : tint.rgb(Theme.highlight(), 0);
        return strikeColor.rgb(own, 0) & 0xFFFFFF;
    }

    @Override
    public void onTick() {
        if (strike.getIndex() == HitAnimations.RECOLOR) HitTint.tick(strikeRgb(), strikeStrength.get() / 100f);
        else HitTint.clear();
    }

    private boolean aura() {
        return mode.getIndex() != NO_AURA;
    }

    /** Every mode but the coins, which keep their own simple look. */
    private boolean glowing() {
        return mode.getIndex() != LITECOIN && aura();
    }

    private static Identifier texture(String path) {
        return Identifier.fromNamespaceAndPath("ghostvisuals", path);
    }

    /** One frame around one player, in coordinates relative to the player's feet. */
    private record Frame(float time, float radius, float height, int color, Vector3f right, Vector3f up, Vector3f toCamera) {}

    private interface Shape {
        void draw(PoseStack.Pose m, VertexConsumer vc, Frame f);
    }

    private void render(LevelRenderContext ctx) {
        if (!isEnabled()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            marks.clear();
            animations.clear();
            HitTint.clear();
            return;
        }
        animations.render(ctx, strikeSize.get());
        if (!aura()) {
            marks.clear();
            return;
        }
        var targets = EnemyTargets.get();
        if (glowing()) {
            glow(ctx, mc, targets);
            return;
        }
        marks.clear();
        if (targets.isEmpty()) return;

        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        var view = mc.gameRenderer.mainCamera();
        Vec3 camera = view.position();
        Vector3f right = new Vector3f(view.leftVector()).negate();
        Vector3f up = new Vector3f(view.upVector());
        float time = (float) (System.nanoTime() % 3_600_000_000_000L / 1e9) * speed.get();

        for (int i = 0; i < Math.min(MAX_TARGETS, targets.size()); i++) {
            Player target = targets.get(i);
            Vec3 at = target.getPosition(partial);
            Vector3f toCamera = new Vector3f((float) (camera.x - at.x), (float) (camera.y - at.y), (float) (camera.z - at.z));
            Frame frame = new Frame(time, radius(target), target.getBbHeight(), color(target, i), right, up, toCamera);

            var pose = ctx.poseStack();
            pose.pushPose();
            pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
            submit(ctx, pose, COIN, frame, this::coins);
            submit(ctx, pose, GLOW, frame, this::coinGlow);
            pose.popPose();
        }
    }

    private float radius(Player target) {
        return (target.getBbWidth() * 0.5f + 0.42f) * size.get();
    }

    private int color(Player target, int i) {
        int color = tint.rgb(Theme.highlight(), i * 0.13f);
        if (colorOnHit.get() && target.hurtTime > 0) color = mix(color, hitRgb(i), Math.min(1, target.hurtTime / 6f));
        return color;
    }

    private int hitRgb(int i) {
        return hitColor.rgb(0xFF3344, i * 0.13f);
    }

    private static void submit(LevelRenderContext ctx, PoseStack pose, Identifier texture, Frame frame, Shape shape) {
        ctx.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(texture),
                (m, vc) -> shape.draw(m, vc, frame));
    }

    @Override
    protected void onDisable() {
        marks.clear();
        animations.clear();
        HitTint.clear();
    }

    // ---- coins ----

    private Vector3f coinAt(Frame f, int i) {
        float a = f.time * 1.3f + TAU * i / 5;
        float y = f.height * 0.55f + f.height * 0.2f * (float) Math.sin(f.time * 1.7f + i * 2.5f);
        return circle(f.radius * 1.1f, a, y);
    }

    private void coins(PoseStack.Pose m, VertexConsumer vc, Frame f) {
        float r = 0.17f * size.get(), depth = 0.025f * size.get();
        int steps = 20;
        for (int i = 0; i < 5; i++) {
            Vector3f c = coinAt(f, i);
            float spin = f.time * 2.6f + i * 1.3f;
            Vector3f side = new Vector3f((float) Math.cos(spin), 0, (float) Math.sin(spin));
            Vector3f normal = new Vector3f(-side.z, 0, side.x);
            for (int face = -1; face <= 1; face += 2) {
                Vector3f middle = new Vector3f(normal).mul(depth * face).add(c);
                for (int s = 0; s < steps; s++) {
                    float a = TAU * s / steps, b = TAU * (s + 1) / steps;
                    // u is mirrored on the back so the letter reads the right way from both sides
                    float ax = (float) Math.cos(a), ay = (float) Math.sin(a), bx = (float) Math.cos(b), by = (float) Math.sin(b);
                    Vector3f pa = new Vector3f(side).mul(ax * r * face).add(middle).add(0, ay * r, 0);
                    Vector3f pb = new Vector3f(side).mul(bx * r * face).add(middle).add(0, by * r, 0);
                    int tint = 0xFFFFFFFF;
                    vertex(vc, m, middle, 0.5f, 0.5f, tint);
                    vertex(vc, m, pa, 0.5f + ax * 0.5f, 0.5f - ay * 0.5f, tint);
                    vertex(vc, m, pb, 0.5f + bx * 0.5f, 0.5f - by * 0.5f, tint);
                    vertex(vc, m, middle, 0.5f, 0.5f, tint);
                }
            }
            for (int s = 0; s < steps; s++) {
                float a = TAU * s / steps, b = TAU * (s + 1) / steps;
                Vector3f pa = new Vector3f(side).mul((float) Math.cos(a) * r).add(c).add(0, (float) Math.sin(a) * r, 0);
                Vector3f pb = new Vector3f(side).mul((float) Math.cos(b) * r).add(c).add(0, (float) Math.sin(b) * r, 0);
                Vector3f offset = new Vector3f(normal).mul(depth);
                // the rim samples the silver edge of the coin picture
                int tint = argb(1, shade(0xFFFFFF, 0.7f + 0.2f * (float) Math.sin(a)));
                vertex(vc, m, new Vector3f(pa).add(offset), 0.5f, 0.04f, tint);
                vertex(vc, m, new Vector3f(pb).add(offset), 0.5f, 0.04f, tint);
                vertex(vc, m, new Vector3f(pb).sub(offset), 0.5f, 0.04f, tint);
                vertex(vc, m, new Vector3f(pa).sub(offset), 0.5f, 0.04f, tint);
            }
        }
    }

    private void coinGlow(PoseStack.Pose m, VertexConsumer vc, Frame f) {
        for (int i = 0; i < 5; i++) billboard(vc, m, f, behind(f, coinAt(f, i)), 0.34f * size.get(), argb(0.45f, f.color));
    }

    // ---- glowing modes: who is marked ----

    /** A player with an effect, kept for a moment after they are gone so it can fade away. */
    private static final class Mark {
        final Player player;
        /** Counts from 0 to 1 while the effect appears and back while it goes. */
        double shown;
        boolean present;
        int order, hurt;
        double hitAt = -9;
        Vec3 at;

        Mark(Player player) {
            this.player = player;
        }
    }

    /** One player in one frame, everything relative to the feet. */
    private record Aura(float t, float r, float h, int color, int other, int wave, float in, float hit, int steps, int seed, float distance) {
        /** From the first colour at 0 to the second at 1. */
        int blend(float by) {
            return WorldFx.mix(color, other, by);
        }
    }

    private final Map<Integer, Mark> marks = new LinkedHashMap<>();
    private double lastFrame;
    /** Animation time; it slows and speeds up with the setting without jumping. */
    private double clock;

    private void glow(LevelRenderContext ctx, Minecraft mc, List<Player> targets) {
        double now = WorldFx.seconds();
        double step = Math.max(0, Math.min(0.1, now - lastFrame));
        lastFrame = now;
        clock = (clock + step * speed.get()) % 3600;
        for (Mark mark : marks.values()) mark.present = false;
        for (int i = 0; i < Math.min(MAX_TARGETS, targets.size()); i++) {
            Player player = targets.get(i);
            Mark mark = marks.get(player.getId());
            if (mark == null || mark.player != player) marks.put(player.getId(), mark = new Mark(player));
            mark.present = true;
            mark.order = i;
        }
        if (marks.isEmpty()) return;

        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        List<Vector3f> places = new ArrayList<>();
        List<Aura> auras = new ArrayList<>();
        List<Boolean> standing = new ArrayList<>();
        for (var it = marks.values().iterator(); it.hasNext(); ) {
            Mark mark = it.next();
            Player player = mark.player;
            mark.shown = mark.present ? Math.min(1, mark.shown + step / FADE_IN) : mark.shown - step / FADE_OUT;
            if (mark.shown <= 0 && !mark.present || player.level() != mc.level) {
                it.remove();
                continue;
            }
            if (mark.at == null || !player.isRemoved()) mark.at = player.getPosition(partial);
            if (player.hurtTime > mark.hurt) mark.hitAt = now;
            mark.hurt = player.hurtTime;
            Vector3f place = WorldDraw.relative(mark.at);
            int color = color(player, mark.order);
            int other = WorldFx.second(second, tint.rgb(Theme.highlight(), mark.order * 0.13f), mark.order * 0.13f);
            if (colorOnHit.get() && player.hurtTime > 0) other = mix(other, hitColor.isAuto() ? 0xFF9060 : mix(hitRgb(mark.order), 0xFFFFFF, 0.25f), Math.min(1, player.hurtTime / 6f));
            float hit = wave.get() ? (float) Math.min(1, (now - mark.hitAt) / HIT) : 1;
            float distance = place.length();
            float eased = (float) (1 - Math.pow(1 - mark.shown, 3));
            // a hit pushes the whole effect outwards for a moment
            float push = 1 + 0.16f * (1 - hit) * (1 - hit);
            auras.add(new Aura((float) clock + mark.order * 0.7f, radius(player) * push * (1.35f - 0.35f * eased), player.getBbHeight(),
                    color, other, colorOnHit.get() ? hitRgb(mark.order) : color, eased, hit, distance > 24 ? 24 : 48, player.getId(), distance));
            places.add(place);
            standing.add(player.onGround());
        }
        if (auras.isEmpty()) return;
        int picked = mode.getIndex();
        WorldFx.submitAbove(ctx, fx -> {
            for (int i = 0; i < auras.size(); i++) {
                Aura f = auras.get(i);
                fx.at.set(places.get(i));
                fx.fade = f.in;
                if (ground.get() && standing.get(i) && picked != RUNE) groundLight(fx, f);
                if (f.hit < 1) shock(fx, f);
                switch (picked) {
                    case RINGS -> rings(fx, f);
                    case ORBITS -> orbits(fx, f);
                    case SQUARES -> squares(fx, f);
                    case CRYSTALS -> crystals(fx, f);
                    case SOULS -> souls(fx, f);
                    case MARKER -> marker(fx, f);
                    case HELIX -> helix(fx, f);
                    case RUNE -> rune(fx, f);
                    case LIGHTNING -> lightning(fx, f);
                    case VORTEX -> vortex(fx, f);
                    default -> { }
                }
                if (sparks.get() && f.distance < 28) sparks(fx, f, picked == VORTEX || picked == RUNE ? 18 : 10);
            }
        });
    }

    // ---- shared parts ----

    private static float lift(Aura f) {
        return 0.015f + f.distance * 0.0016f;
    }

    private void groundLight(WorldFx fx, Aura f) {
        fx.second(f.other).shape(WorldFx.GROUND, 0, WorldFx.turn(f.t * 0.16), 0).flat(lift(f), f.r * 1.55f, 1, f.color);
    }

    /** The wave running along the ground after a hit. */
    private void shock(WorldFx fx, Aura f) {
        float out = 1 - (1 - f.hit) * (1 - f.hit);
        fx.second(f.other).shape(WorldFx.CIRCLE, out, 0, f.hit).flat(lift(f) + 0.01f, f.r * 2.9f, 1 - f.hit * f.hit, f.wave);
        band(fx, f, f.r * (1 + 0.7f * out), f.h * 0.55f, 0, 0, 0.11f * (1 - f.hit), (1 - f.hit) * 0.9f);
    }

    /** Small lights drifting up around the body. */
    private void sparks(WorldFx fx, Aura f, int count) {
        for (int i = 0; i < count; i++) {
            double cycle = f.t * (0.35 + 0.3 * WorldFx.hash(i * 3 + 1)) + WorldFx.hash(i * 3 + 2);
            float t = WorldFx.turn(cycle);
            int seed = i * 151 + (int) Math.floor(cycle) * 17 + f.seed;
            float a = TAU * WorldFx.hash(seed) + t * 1.4f;
            Vector3f p = circle(f.r * (0.8f + 0.45f * WorldFx.hash(seed + 1)), a, f.h * (0.02f + 1.05f * t));
            float alpha = Math.min(1, t * 7) * (1 - t) * (0.7f + 0.3f * (float) Math.sin(f.t * 11 + i));
            float half = (0.028f + 0.03f * WorldFx.hash(seed + 2)) * size.get();
            if (i % 3 == 0) fx.star(p, half * 2.3f, alpha, f.blend(t));
            else fx.ball(p, half, 1, alpha, f.blend(t));
        }
    }

    /** A full circle with a bright spot running around it at {@code head}; {@code sway} tilts it a little. */
    private void band(WorldFx fx, Aura f, float r, float y, float sway, float head, float half, float alpha) {
        int n = f.steps;
        Vector3f[] p = new Vector3f[n + 1];
        float[] w = new float[n + 1], o = new float[n + 1];
        int[] c = new int[n + 1];
        for (int i = 0; i <= n; i++) {
            float a = TAU * i / n;
            float bright = 0.5f + 0.5f * (float) Math.cos(a - head);
            p[i] = circle(r, a, y + sway * (float) Math.sin(a + head * 0.5f));
            if (i == n) p[i].set(p[0]);
            w[i] = half * (0.65f + 0.5f * bright);
            o[i] = alpha * (0.6f + 0.4f * bright);
            c[i] = f.blend(1 - bright);
        }
        fx.ribbon(p, w, o, c, 0.2f, 0.65f);
    }

    /** A line with a glow that gets thinner and weaker from its first point to the last. */
    private static void comet(WorldFx fx, Aura f, Vector3f[] points, float half, float alpha) {
        int n = points.length;
        float[] w = new float[n], o = new float[n];
        int[] c = new int[n];
        for (int i = 0; i < n; i++) {
            float left = 1 - i / (n - 1f);
            w[i] = half * (0.12f + 0.88f * left);
            o[i] = alpha * left * (0.35f + 0.65f * left);
            c[i] = f.blend(1 - left);
        }
        fx.ribbon(points, w, o, c, 0.24f, 0.6f);
    }

    // ---- rings ----

    /** Two rings passing each other between feet and head, each dragging a curtain of light. */
    private void rings(WorldFx fx, Aura f) {
        for (int k = 0; k < 2; k++) {
            float phase = f.t * 1.7f + k * (float) Math.PI;
            float y = f.h * (0.5f + 0.48f * (float) Math.sin(phase));
            float drag = f.h * 0.45f * (float) Math.cos(phase);
            float r = f.r * (k == 0 ? 1 : 0.93f), head = f.t * (k == 0 ? 2.6f : -2.2f);
            int n = f.steps;
            float sway = 0.05f * f.h;
            fx.shape(WorldFx.CURTAIN, 0, WorldFx.turn(f.t * 0.1), 0);
            for (int i = 0; i < n; i++) {
                float a = TAU * i / n, b = TAU * (i + 1) / n;
                float ya = y + sway * (float) Math.sin(a + head * 0.5f), yb = y + sway * (float) Math.sin(b + head * 0.5f);
                int ca = f.blend(0.5f - 0.5f * (float) Math.cos(a - head)), cb = f.blend(0.5f - 0.5f * (float) Math.cos(b - head));
                Vector3f ta = circle(r, a, ya), tb = circle(r, b, yb);
                fx.vertex(ta, i / (float) n, 1, 0.75f, ca);
                fx.vertex(tb, (i + 1f) / n, 1, 0.75f, cb);
                fx.vertex(tb.x, tb.y - drag, tb.z, (i + 1f) / n, 0, 0.75f, cb);
                fx.vertex(ta.x, ta.y - drag, ta.z, i / (float) n, 0, 0.75f, ca);
            }
            band(fx, f, r, y, sway, head, 0.085f * size.get(), 1);
            Vector3f lead = circle(r, head, y + sway * (float) Math.sin(head * 1.5f));
            fx.star(lead, 0.17f * size.get(), 0.9f, f.color);
        }
    }

    // ---- orbits ----

    /** Three tilted orbits like in an atom, each with a comet racing along it. */
    private void orbits(WorldFx fx, Aura f) {
        for (int ring = 0; ring < 3; ring++) {
            float yaw = f.t * 0.45f + ring * TAU / 3, tilt = 0.62f + 0.08f * (float) Math.sin(f.t * 0.8f + ring * 2);
            float r = f.r * (1.02f + 0.07f * ring);
            int n = f.steps;
            Vector3f[] loop = new Vector3f[n + 1];
            float[] w = new float[n + 1], o = new float[n + 1];
            int[] c = new int[n + 1];
            for (int i = 0; i <= n; i++) {
                loop[i] = orbit(f, r, TAU * (i % n) / n, tilt, yaw);
                w[i] = 0.035f * size.get();
                o[i] = 0.42f;
                c[i] = f.blend(ring * 0.5f);
            }
            fx.ribbon(loop, w, o, c, 0.18f, 0.3f);
            float direction = ring == 1 ? -1 : 1, head = f.t * (3.0f + ring * 0.45f) * direction + ring * 2;
            for (int twin = 0; twin < 2; twin++) {
                Vector3f[] tail = new Vector3f[f.steps / 2];
                for (int i = 0; i < tail.length; i++) {
                    tail[i] = orbit(f, r, head + twin * (float) Math.PI - direction * 2.3f * i / (tail.length - 1), tilt, yaw);
                }
                comet(fx, f, tail, 0.085f * size.get(), 1);
                fx.ball(tail[0], 0.15f * size.get(), 1, 0.95f, f.color);
                if (twin == 0) fx.star(tail[0], 0.24f * size.get(), 0.9f, f.color);
            }
        }
    }

    private static Vector3f orbit(Aura f, float r, float a, float tilt, float yaw) {
        return circle(r, a, 0).rotateX(tilt).rotateY(yaw).add(0, f.h * 0.54f, 0);
    }

    // ---- squares ----

    private static final int[][] FACES = {{0, 1, 3, 2}, {4, 6, 7, 5}, {0, 4, 5, 1}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 5, 7, 3}};

    private Vector3f squareAt(Aura f, int i, float t) {
        float a = t * (i % 2 == 0 ? 1.15f : -0.85f) + TAU * i / 9;
        float y = f.h * (0.1f + 0.86f * ((i * 0.618f) % 1)) + 0.09f * (float) Math.sin(t * 2 + i);
        return circle(f.r * (1.03f + 0.18f * (i % 3 - 1)), a, y);
    }

    /** Glass cubes with shining edges, each pulling a short trail. */
    private void squares(WorldFx fx, Aura f) {
        for (int i = 0; i < 9; i++) {
            Vector3f c = squareAt(f, i, f.t);
            float r = (0.065f + 0.028f * (i % 3)) * size.get() * (1 + 0.12f * (float) Math.sin(f.t * 3 + i * 1.7f));
            int rgb = f.blend((i % 4) / 3f);
            Vector3f[] tail = new Vector3f[9];
            for (int k = 0; k < tail.length; k++) tail[k] = squareAt(f, i, f.t - k * 0.055f);
            comet(fx, f, tail, r * 1.1f, 0.6f);
            fx.ball(c, r * 3.4f, 0, 0.75f, rgb);
            Vector3f[] p = new Vector3f[8];
            float spin = f.t * 1.5f + i;
            for (int k = 0; k < 8; k++) {
                p[k] = new Vector3f((k & 1) == 0 ? -r : r, (k & 2) == 0 ? -r : r, (k & 4) == 0 ? -r : r)
                        .rotateX(spin * 0.7f).rotateY(spin);
            }
            Vector3f eye = new Vector3f(fx.at).add(c).negate();
            for (int pass = 0; pass < 2; pass++) {
                for (int[] q : FACES) {
                    Vector3f middle = new Vector3f(p[q[0]]).add(p[q[2]]).mul(0.5f);
                    // the far walls first, the near ones over them
                    if (middle.dot(eye) > middle.lengthSquared() != (pass == 1)) continue;
                    float lit = 0.5f + 0.5f * middle.y / Math.max(1e-4f, middle.length());
                    fx.shape(WorldFx.FACE, 0.055f, WorldFx.turn(f.t * 0.35 + i * 0.13), lit);
                    fx.vertex(p[q[0]].x + c.x, p[q[0]].y + c.y, p[q[0]].z + c.z, 0, 0, 1, rgb);
                    fx.vertex(p[q[1]].x + c.x, p[q[1]].y + c.y, p[q[1]].z + c.z, 1, 0, 1, rgb);
                    fx.vertex(p[q[2]].x + c.x, p[q[2]].y + c.y, p[q[2]].z + c.z, 1, 1, 1, rgb);
                    fx.vertex(p[q[3]].x + c.x, p[q[3]].y + c.y, p[q[3]].z + c.z, 0, 1, 1, rgb);
                }
            }
        }
    }

    // ---- crystals ----

    private static final int CRYSTAL_COUNT = 6;

    /** The wave the crystals ride on; it goes up and down three times around the body. */
    private static Vector3f crystalPath(Aura f, float a) {
        return circle(f.r * 1.1f, a + f.t * 0.6f, f.h * (0.53f + 0.17f * (float) Math.cos(a * 3) + 0.03f * (float) Math.sin(f.t * 1.8f + a)));
    }

    /** Cut crystals hanging on a wave of light. */
    private void crystals(WorldFx fx, Aura f) {
        int n = f.steps;
        Vector3f[] loop = new Vector3f[n + 1];
        float[] w = new float[n + 1], o = new float[n + 1];
        int[] c = new int[n + 1];
        for (int i = 0; i <= n; i++) {
            float a = TAU * (i % n) / n;
            loop[i] = crystalPath(f, a);
            float run = 0.5f + 0.5f * (float) Math.cos(a * 2 - f.t * 3);
            w[i] = (0.03f + 0.03f * run) * size.get();
            o[i] = 0.25f + 0.5f * run;
            c[i] = f.blend(run);
        }
        fx.ribbon(loop, w, o, c, 0.18f, 0.4f);

        float length = 0.21f * size.get(), width = 0.075f * size.get();
        for (int i = 0; i < CRYSTAL_COUNT; i++) {
            Vector3f at = crystalPath(f, TAU * i / CRYSTAL_COUNT);
            int rgb = f.blend(i % 2 == 0 ? 0.1f : 0.8f);
            // almost upright, leaning towards the body
            Vector3f axis = new Vector3f(-at.x * 0.35f, 1, -at.z * 0.35f).normalize();
            Vector3f u = new Vector3f(axis).cross(1, 0, 0.3f).normalize(), v = new Vector3f(axis).cross(u);
            float spin = f.t * 1.3f + i;
            Vector3f top = new Vector3f(axis).mul(length), bottom = new Vector3f(axis).mul(-length * 1.35f);
            Vector3f[] belt = new Vector3f[6];
            for (int k = 0; k < 6; k++) {
                float a = spin + TAU * k / 6;
                belt[k] = new Vector3f(u).mul((float) Math.cos(a) * width).add(new Vector3f(v).mul((float) Math.sin(a) * width))
                        .add(new Vector3f(axis).mul(length * 0.18f));
            }
            fx.ball(at, 0.3f * size.get(), 0, 0.85f, rgb);
            Vector3f eye = new Vector3f(fx.at).add(at).negate();
            for (int pass = 0; pass < 2; pass++) {
                for (int k = 0; k < 6; k++) {
                    Vector3f a = belt[k], b = belt[(k + 1) % 6];
                    Vector3f out = new Vector3f(a).add(b).sub(new Vector3f(axis).mul(length * 0.36f));
                    if (out.dot(eye) > 0 != (pass == 1)) continue;
                    // neighbouring sides catch the light differently, which makes it look cut
                    float lit = k % 2 == 0 ? 0.25f : 0.8f;
                    float sweep = WorldFx.turn(f.t * 0.3 + i * 0.17);
                    facet(fx, at, top, a, b, 0.045f, sweep, lit + 0.2f, rgb);
                    facet(fx, at, bottom, a, b, 0.035f, sweep, 1 - lit, rgb);
                }
            }
            float twinkle = (float) Math.pow(0.5 + 0.5 * Math.sin(f.t * 2.3f + i * 2.1f), 8);
            if (twinkle > 0.02f) fx.star(new Vector3f(top).mul(0.8f).add(at), 0.22f * size.get() * twinkle, twinkle, rgb);
        }
    }

    private static void facet(WorldFx fx, Vector3f at, Vector3f tip, Vector3f a, Vector3f b, float edge, float sweep, float lit, int rgb) {
        fx.shape(WorldFx.FACET, edge, sweep, lit);
        fx.vertex(tip.x + at.x, tip.y + at.y, tip.z + at.z, 0, 1, 1, rgb);
        fx.vertex(a.x + at.x, a.y + at.y, a.z + at.z, -1, 0, 1, rgb);
        fx.vertex(b.x + at.x, b.y + at.y, b.z + at.z, 1, 0, 1, rgb);
        fx.vertex(tip.x + at.x, tip.y + at.y, tip.z + at.z, 0, 1, 1, rgb);
    }

    // ---- souls ----

    private static Vector3f soulAt(Aura f, int soul, float t, float twist) {
        float a = t * 2.7f + TAU * soul / 3;
        float wobble = twist * 0.06f * (float) Math.sin(t * 9 + soul);
        float y = f.h * (0.52f + 0.4f * (float) Math.sin(t * 1.7f + soul * 2.1f)) + twist * 0.06f * (float) Math.cos(t * 9 + soul);
        return circle(f.r * (1.02f + 0.1f * (float) Math.sin(t * 1.1f + soul * 1.3f)) + wobble, a, y);
    }

    /** Three spirits climbing and diving around the body with long silky tails. */
    private void souls(WorldFx fx, Aura f) {
        int n = f.steps * 3 / 4;
        for (int soul = 0; soul < 3; soul++) {
            Vector3f[] wide = new Vector3f[n], one = new Vector3f[n], two = new Vector3f[n];
            for (int k = 0; k < n; k++) {
                float back = k / (n - 1f);
                float t = f.t - back * 1.05f;
                wide[k] = soulAt(f, soul, t, 0);
                one[k] = soulAt(f, soul, t, Math.min(1, back * 4));
                two[k] = soulAt(f, soul, t, -Math.min(1, back * 4));
            }
            float s = size.get();
            comet(fx, f, wide, 0.2f * s, 0.75f);
            comet(fx, f, one, 0.045f * s, 0.9f);
            comet(fx, f, two, 0.045f * s, 0.9f);
            fx.ball(wide[0], 0.27f * s, 0, 0.9f, f.color);
            fx.ball(wide[0], 0.13f * s, 1, 1, f.color);
            fx.star(wide[0], 0.3f * s, 0.75f + 0.25f * (float) Math.sin(f.t * 9 + soul), f.color);
        }
    }

    // ---- marker ----

    /** An aiming mark over the chest: it closes in when somebody is picked, then turns and breathes. */
    private void marker(WorldFx fx, Aura f) {
        // pulled towards the camera so the body does not cover it
        Vector3f middle = new Vector3f(0, f.h * 0.6f, 0);
        Vector3f near = new Vector3f(fx.at).add(middle).negate();
        float distance = near.length();
        float pull = Math.min(0.55f, distance * 0.5f);
        if (distance > 0.01f) middle.add(near.mul(pull / distance));
        float scale = distance > 0.01f ? 1 - pull / distance : 1;
        float breath = 0.5f + 0.5f * (float) Math.sin(f.t * 3.2f);
        float roll = f.t * 0.13f + 0.05f * (float) Math.sin(f.t * 0.9f) + (1 - f.in) * 0.25f + (1 - f.hit) * 0.12f;
        float half = f.r * 1.22f * scale * (1 + 1.1f * (1 - f.in)) * (1 + 0.05f * breath);
        fx.second(f.other).shape(WorldFx.AIM, breath, WorldFx.turn(roll), 0);
        fx.sprite(middle.x, middle.y, middle.z, half, 1, f.color);
    }

    // ---- helix ----

    /** Two strands winding around the body like DNA, with beads running up them. */
    private void helix(WorldFx fx, Aura f) {
        int n = f.steps;
        for (int strand = 0; strand < 2; strand++) {
            Vector3f[] p = new Vector3f[n + 1];
            float[] w = new float[n + 1], o = new float[n + 1];
            int[] c = new int[n + 1];
            for (int i = 0; i <= n; i++) {
                float up = i / (float) n;
                p[i] = helixAt(f, strand, up);
                float ends = Math.min(1, Math.min(up, 1 - up) * 6);
                float run = (float) Math.pow(0.5 + 0.5 * Math.cos(TAU * (up * 2 - f.t * 0.7f)), 3);
                w[i] = (0.06f + 0.04f * run) * size.get();
                o[i] = ends * (0.65f + 0.35f * run);
                c[i] = f.blend(strand == 0 ? up : 1 - up);
            }
            fx.ribbon(p, w, o, c, 0.24f, 0.6f);
            for (int bead = 0; bead < 6; bead++) {
                float up = WorldFx.turn(f.t * 0.16 + bead / 6.0);
                float ends = Math.min(1, Math.min(up, 1 - up) * 8);
                fx.ball(helixAt(f, strand, up), 0.12f * size.get(), 1, ends, f.blend(strand == 0 ? up : 1 - up));
            }
        }
    }

    private static Vector3f helixAt(Aura f, int strand, float up) {
        float belly = 1 + 0.12f * (float) Math.sin(up * Math.PI);
        return circle(f.r * belly, up * TAU * 1.5f + strand * (float) Math.PI - f.t * 1.5f, f.h * (0.02f + 1.02f * up));
    }

    // ---- magic circle ----

    /** A circle of signs under the feet, a smaller one over the head and light rising between them. */
    private void rune(WorldFx fx, Aura f) {
        float spin = WorldFx.turn(f.t * 0.05);
        fx.second(f.other).shape(WorldFx.RUNE, f.in, spin, 0).flat(lift(f), f.r * 2.15f, 1, f.color);
        float above = f.h + 0.32f + 0.04f * (float) Math.sin(f.t * 1.6f);
        fx.shape(WorldFx.RUNE, f.in, WorldFx.turn(-f.t * 0.09), 0).flat(above, f.r * 1.05f, 0.9f, f.color);
        float r = f.r * 2.15f * 0.84f;
        int n = f.steps;
        fx.shape(WorldFx.CURTAIN, 0, WorldFx.turn(f.t * 0.12), 0);
        for (int i = 0; i < n; i++) {
            float a = TAU * i / n, b = TAU * (i + 1) / n;
            Vector3f pa = circle(r, a, lift(f)), pb = circle(r, b, lift(f));
            float ta = f.h * (0.32f + 0.1f * (float) Math.sin(a * 5 + f.t * 2)), tb = f.h * (0.32f + 0.1f * (float) Math.sin(b * 5 + f.t * 2));
            int ca = f.blend(0.5f + 0.5f * (float) Math.cos(a)), cb = f.blend(0.5f + 0.5f * (float) Math.cos(b));
            fx.vertex(pa, i / (float) n, 1, 0.6f, ca);
            fx.vertex(pb, (i + 1f) / n, 1, 0.6f, cb);
            fx.vertex(pb.x, pb.y + tb, pb.z, (i + 1f) / n, 0, 0.6f, cb);
            fx.vertex(pa.x, pa.y + ta, pa.z, i / (float) n, 0, 0.6f, ca);
        }
    }

    // ---- lightning ----

    /** Short electric arcs jumping over the body, redrawn many times a second. */
    private void lightning(WorldFx fx, Aura f) {
        for (int arc = 0; arc < 6; arc++) {
            double cycle = f.t * 2.1 + arc / 6.0;
            float t = WorldFx.turn(cycle);
            int seed = arc * 911 + (int) Math.floor(cycle) * 37 + f.seed * 5;
            float flash = (1 - t) * (0.65f + 0.35f * WorldFx.hash(seed + (int) (t * 9)));
            float from = TAU * WorldFx.hash(seed + 1), sweep = (1.1f + 1.7f * WorldFx.hash(seed + 2)) * (WorldFx.hash(seed + 3) > 0.5f ? 1 : -1);
            float low = f.h * (0.02f + 0.45f * WorldFx.hash(seed + 4)), high = f.h * (0.55f + 0.5f * WorldFx.hash(seed + 5));
            int shake = seed + (int) (t * 7) * 101;
            int n = 13;
            Vector3f[] p = new Vector3f[n];
            float[] w = new float[n], o = new float[n];
            int[] c = new int[n];
            for (int i = 0; i < n; i++) {
                float along = i / (n - 1f), loose = (float) Math.sin(along * Math.PI);
                float jag = (WorldFx.hash(shake + i * 3) - 0.5f) * 0.42f * (0.35f + loose);
                float y = low + (high - low) * along + (WorldFx.hash(shake + i * 3 + 1) - 0.5f) * 0.24f * loose;
                p[i] = circle(f.r * (1.02f + 0.2f * loose) + (WorldFx.hash(shake + i * 3 + 2) - 0.5f) * 0.18f, from + sweep * along + jag, y);
                w[i] = (0.07f + 0.05f * loose) * size.get();
                o[i] = flash;
                c[i] = f.blend(along);
            }
            fx.ribbon(p, w, o, c, 0.17f, 0.9f);
            // a branch leaving the middle of the arc
            int fork = 4 + (int) (WorldFx.hash(seed + 6) * 5);
            Vector3f[] branch = new Vector3f[5];
            branch[0] = p[fork];
            for (int i = 1; i < 5; i++) {
                branch[i] = new Vector3f(p[fork]).mul(1 + 0.09f * i, 1, 1 + 0.09f * i)
                        .add((WorldFx.hash(shake + 60 + i) - 0.5f) * 0.16f, -0.07f * i + (WorldFx.hash(shake + 70 + i) - 0.5f) * 0.12f,
                                (WorldFx.hash(shake + 80 + i) - 0.5f) * 0.16f);
            }
            comet(fx, f, branch, 0.065f * size.get(), flash * 0.9f);
            fx.ball(p[0], 0.13f * size.get(), 1, flash, f.color);
            fx.star(p[n - 1], 0.2f * size.get(), flash, f.other);
        }
        // the charge gathered around the feet and the chest
        band(fx, f, f.r * 0.98f, f.h * 0.06f, 0.02f, f.t * 5, 0.05f * size.get(), 0.6f);
    }

    // ---- vortex ----

    /** A whirlwind: ribbons of light turning faster near the ground, wider towards the top. */
    private void vortex(WorldFx fx, Aura f) {
        int lanes = 11, n = f.steps / 2;
        for (int lane = 0; lane < lanes; lane++) {
            float level = WorldFx.turn(lane / (double) lanes + f.t * 0.07);
            float ends = Math.min(1, Math.min(level, 1 - level) * 7);
            float r = f.r * (0.62f + 0.72f * level * level + 0.05f * (float) Math.sin(f.t * 2 + lane));
            float head = f.t * (4.6f - 2.0f * level) + lane * 2.4f;
            float reach = 2.0f + 1.5f * WorldFx.hash(lane * 7);
            Vector3f[] p = new Vector3f[n];
            for (int i = 0; i < n; i++) {
                float back = i / (n - 1f);
                p[i] = circle(r * (1 - 0.06f * back), head - reach * back, f.h * (0.02f + 1.05f * level - 0.10f * back));
            }
            float[] w = new float[n], o = new float[n];
            int[] c = new int[n];
            for (int i = 0; i < n; i++) {
                float back = i / (n - 1f), body = (float) Math.sin(Math.PI * Math.pow(back, 0.6));
                w[i] = (0.03f + 0.10f * body) * size.get();
                o[i] = ends * (0.25f + 0.75f * body);
                c[i] = f.blend(level * 0.7f + back * 0.3f);
            }
            fx.ribbon(p, w, o, c, lane % 3 == 0 ? 0.3f : 0.14f, 0.45f);
        }
    }

    // ---- geometry ----

    private static Vector3f circle(float radius, float angle, float y) {
        return new Vector3f((float) Math.cos(angle) * radius, y, (float) Math.sin(angle) * radius);
    }

    /** A step away from the camera, so a glow sits behind its shape instead of washing it out. */
    private static Vector3f behind(Frame f, Vector3f p) {
        Vector3f away = new Vector3f(p).sub(f.toCamera);
        return away.lengthSquared() < 1e-4f ? p : away.normalize().mul(0.12f).add(p);
    }

    private static void billboard(VertexConsumer vc, PoseStack.Pose m, Frame f, Vector3f c, float half, int color) {
        Vector3f x = new Vector3f(f.right).mul(half), y = new Vector3f(f.up).mul(half);
        vertex(vc, m, new Vector3f(c).sub(x).sub(y), 0, 1, color);
        vertex(vc, m, new Vector3f(c).add(x).sub(y), 1, 1, color);
        vertex(vc, m, new Vector3f(c).add(x).add(y), 1, 0, color);
        vertex(vc, m, new Vector3f(c).sub(x).add(y), 0, 0, color);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose m, Vector3f p, float u, float v, int color) {
        vc.addVertex(m, p.x, p.y, p.z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(0xF000F0).setNormal(m, 0, 1, 0);
    }

    private static int argb(float alpha, int rgb) {
        return (int) (Math.max(0, Math.min(1, alpha)) * 255) << 24 | rgb;
    }

    private static int mix(int from, int to, float by) {
        int r = (int) ((from >> 16 & 255) + ((to >> 16 & 255) - (from >> 16 & 255)) * by);
        int g = (int) ((from >> 8 & 255) + ((to >> 8 & 255) - (from >> 8 & 255)) * by);
        int b = (int) ((from & 255) + ((to & 255) - (from & 255)) * by);
        return r << 16 | g << 8 | b;
    }

    private static int shade(int rgb, float by) {
        return mix(rgb, 0, 1 - by);
    }
}
