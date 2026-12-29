package com.ghostvisuals.client.module.modules.visuals;

import com.ghostvisuals.client.gui.Msdf;
import com.ghostvisuals.client.gui.Theme;
import com.ghostvisuals.client.module.Category;
import com.ghostvisuals.client.module.Module;
import com.ghostvisuals.client.module.setting.ColorSetting;
import com.ghostvisuals.client.module.setting.ModeSetting;
import com.ghostvisuals.client.module.setting.NumberSetting;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Extra particles drawn as real shapes (star, heart, snowflake...) in a picked colour (the GUI accent by default).
 * They are visual only and exist only on this client.
 */
public final class Particles extends Module {
    private static final String[] TYPES = {"Star", "Twinkle", "Snowflake", "Heart", "Note", "Dot", "Diamond", "Flower", "Bolt", "Cloud", "Moon", "Sun", "Clover", "Plus",
            "Wavy line", "Loopy line", "Coiled line", "Zigzag line", "Mixed lines"};
    private static final String[] GLYPHS = {"\uE109", "\uE109", "\u2744", "\u2764", "\u266A", "\u25CF", "\u25C6", "\u273F",
            "\u26A1", "\u2601", "\u263E", "\u2600", "\u2663", "\u271A"};
    /** Per tick vertical drift of each shape: negative falls, positive rises. */
    private static final float[] FALL = {-.006f, .008f, -.035f, .018f, .016f, 0f, -.01f, -.025f, -.01f, -.004f, -.006f, .004f, .02f, -.01f};
    /** From this one on they are not shapes but lines that crawl through the air. */
    private static final int LINES = GLYPHS.length;
    private static float fall(int type) { return type < LINES ? FALL[type] : 0f; }
    /** Types drawn without the glossy highlight (thin shapes). */
    private static boolean flat(int t) { return t == 1 || t == 2 || t == 8; }
    private static int mix(int rgb, int to, float a) {
        int r = (int)(((rgb >> 16) & 255) * (1 - a) + ((to >> 16) & 255) * a);
        int g = (int)(((rgb >> 8) & 255) * (1 - a) + ((to >> 8) & 255) * a);
        int b = (int)((rgb & 255) * (1 - a) + (to & 255) * a);
        return (r << 16) | (g << 8) | b;
    }
    private static final int MAX = 300;

    private final ColorSetting color = add(new ColorSetting("Color"));
    private final ModeSetting ambientType = add(new ModeSetting("Map type", TYPES, 2));
    private final NumberSetting ambient = add(new NumberSetting("Map amount", 12, 0, 100, 1, "/s").asPercent());
    private final NumberSetting radius = add(new NumberSetting("Map radius", 12, 4, 24, 1, " blocks"));
    private final ModeSetting moveType = add(new ModeSetting("Walking type", TYPES, 0));
    private final NumberSetting move = add(new NumberSetting("Walking amount", 6, 0, 60, 1, "/s").asPercent());
    private final ModeSetting jumpType = add(new ModeSetting("Jump type", TYPES, 1));
    private final NumberSetting jump = add(new NumberSetting("Jump amount", 8, 0, 60, 1).asPercent());
    private final ModeSetting hitType = add(new ModeSetting("Hit type", TYPES, 3));
    private final NumberSetting hit = add(new NumberSetting("Hit amount", 10, 0, 80, 1).asPercent());
    private final NumberSetting size = add(new NumberSetting("Size", 100, 40, 250, 10, "%").asPercent(100f));

    private static final class P {
        double x, y, z, px, py, pz, vx, vy, vz;
        float rot, prot, spin, size, drag, buoy;
        int age, life, type;
        boolean ambient;
        ParticleLine line;
    }

    private final List<P> list = new ArrayList<>();
    private final Random rnd = new Random();
    private boolean wasOnGround = true;
    private static Particles instance;

    public Particles() {
        super("Particles", "Shapes and squiggles on the map, when walking, jumping and hitting", Category.VISUALS);
        instance = this;
        LevelRenderEvents.COLLECT_SUBMITS.register(this::render);
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hitResult) -> {
            if (instance != null && instance.isEnabled() && level.isClientSide()) instance.onHit(entity);
            return InteractionResult.PASS;
        });
    }

    @Override
    protected void onDisable() {
        list.clear();
        wasOnGround = true;
    }

    private int perTick(float perSecond) {
        float v = perSecond / 20f;
        int n = (int) v;
        if (rnd.nextFloat() < v - n) n++;
        return n;
    }

    private P add(int type, double x, double y, double z, double vx, double vy, double vz, int life, float size, boolean ambient) {
        if (list.size() >= MAX) list.remove(0);
        P p = new P();
        p.type = type;
        p.x = p.px = x; p.y = p.py = y; p.z = p.pz = z;
        p.vx = vx; p.vy = vy; p.vz = vz;
        p.life = life;
        p.size = size * this.size.get() / 100f;
        p.ambient = ambient;
        p.drag = ambient ? 1f : .9f;
        p.buoy = ambient ? 0f : fall(type) * .25f;
        p.rot = p.prot = rnd.nextFloat() * 6.28f;
        p.spin = (rnd.nextFloat() - .5f) * (type == 2 || type == 7 ? .12f : .05f);
        if (type >= LINES) {
            // a line keeps its place and finds its own way from there
            float drag = ambient ? 1f : .94f, speed = ambient ? .035f + rnd.nextFloat() * .04f : .07f + rnd.nextFloat() * .07f;
            double a = rnd.nextDouble() * Math.PI * 2, up = ambient ? (rnd.nextDouble() - .5) * .9 : .25 + rnd.nextDouble() * .6;
            org.joml.Vector3f heading = new org.joml.Vector3f((float) Math.cos(a), (float) up, (float) Math.sin(a));
            if (!ambient) heading.add((float) vx * 6, (float) vy * 3, (float) vz * 6);
            if (heading.lengthSquared() < 1e-4f) heading.set(0, 1, 0);
            p.life = life = ambient ? life : life + 14;
            p.line = new ParticleLine(type - LINES, p.size * (ambient ? 1.15f : 1.3f), heading.normalize(), speed, drag, life, rnd);
            p.vx = p.vy = p.vz = 0;
        }
        list.add(p);
        return p;
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null || mc.level == null) { list.clear(); return; }
        if (mc.isPaused()) return;

        for (int i = list.size() - 1; i >= 0; i--) {
            P p = list.get(i);
            p.px = p.x; p.py = p.y; p.pz = p.z; p.prot = p.rot;
            p.x += p.vx; p.y += p.vy; p.z += p.vz;
            p.vx *= p.drag; p.vz *= p.drag; p.vy = p.vy * p.drag + p.buoy;
            if (p.ambient && p.line == null) p.x += Math.sin((p.age + p.life) * .09) * .006;
            p.rot += p.spin;
            if (++p.age >= p.life) list.remove(i);
        }

        float r = radius.get();
        int at = ambientType.getIndex();
        for (int i = perTick(ambient.get()); i > 0; i--) {
            double a = rnd.nextDouble() * Math.PI * 2, d = Math.sqrt(rnd.nextDouble()) * r;
            add(at, player.getX() + Math.cos(a) * d, player.getY() + rnd.nextDouble() * 7 - 1, player.getZ() + Math.sin(a) * d,
                    (rnd.nextDouble() - .5) * .01, fall(at) * (.7 + rnd.nextDouble() * .6), (rnd.nextDouble() - .5) * .01,
                    70 + rnd.nextInt(70), .28f + rnd.nextFloat() * .16f, true);
        }

        var v = player.getDeltaMovement();
        boolean ground = player.onGround();
        if (ground && v.x * v.x + v.z * v.z > 0.0025) {
            int mt = moveType.getIndex();
            for (int i = perTick(move.get()); i > 0; i--)
                add(mt, player.getX() + (rnd.nextDouble() - .5) * .6, player.getY() + .15, player.getZ() + (rnd.nextDouble() - .5) * .6,
                        -v.x * .15, .03 + rnd.nextDouble() * .03, -v.z * .15, 18 + rnd.nextInt(14), .16f + rnd.nextFloat() * .08f, false);
        }

        if (wasOnGround && !ground && v.y > 0.1) {
            int jt = jumpType.getIndex();
            for (int i = (int) jump.get(); i > 0; i--) {
                double a = rnd.nextDouble() * Math.PI * 2, s = .05 + rnd.nextDouble() * .08;
                add(jt, player.getX() + Math.cos(a) * .3, player.getY() + .1, player.getZ() + Math.sin(a) * .3,
                        Math.cos(a) * s, .03 + rnd.nextDouble() * .06, Math.sin(a) * s, 24 + rnd.nextInt(16), .18f + rnd.nextFloat() * .1f, false);
            }
        }
        wasOnGround = ground;
    }

    private void onHit(Entity target) {
        int ht = hitType.getIndex();
        double cy = target.getY() + target.getBbHeight() * .6;
        for (int i = (int) hit.get(); i > 0; i--)
            add(ht, target.getX() + (rnd.nextDouble() - .5) * target.getBbWidth(), cy + (rnd.nextDouble() - .5) * .5,
                    target.getZ() + (rnd.nextDouble() - .5) * target.getBbWidth(),
                    (rnd.nextDouble() - .5) * .25, rnd.nextDouble() * .18 + .02, (rnd.nextDouble() - .5) * .25,
                    24 + rnd.nextInt(16), .2f + rnd.nextFloat() * .12f, false);
    }

    private void render(LevelRenderContext ctx) {
        if (!isEnabled() || list.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        var camEntity = mc.getCameraEntity();
        if (camEntity == null || mc.level == null) return;
        var cam = mc.gameRenderer.mainCamera().position();
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        double yr = Math.toRadians(camEntity.getViewYRot(pt)), pr = Math.toRadians(camEntity.getViewXRot(pt));
        float fx = (float)(-Math.sin(yr) * Math.cos(pr)), fy = (float)-Math.sin(pr), fz = (float)(Math.cos(yr) * Math.cos(pr));
        float rx = (float)-Math.cos(yr), ry = 0f, rz = (float)-Math.sin(yr);
        float ux = ry * fz - rz * fy, uy = rz * fx - rx * fz, uz = rx * fy - ry * fx;
        int accent = Theme.accent();

        boolean lines = false;
        for (P p : list) {
            float fade = Math.min(1f, Math.min((p.age + pt) / 8f, (p.life - p.age - pt) / 14f));
            if (fade <= .02f) continue;
            if (p.line != null) {
                lines = true;
                continue;
            }
            float k = (p.type <= 1 ? .85f + .15f * (float)Math.sin((p.age + pt) * .5 + p.life) : 1f);
            float s = p.size * k * (.6f + .4f * Math.min(1f, (p.age + pt) / 6f));
            double x = p.px + (p.x - p.px) * pt - cam.x, y = p.py + (p.y - p.py) * pt - cam.y, z = p.pz + (p.z - p.pz) * pt - cam.z;
            float th = p.prot + (p.rot - p.prot) * pt;
            float c = (float)Math.cos(th) * s, sn = (float)Math.sin(th) * s;
            double dist = Math.sqrt(x * x + y * y + z * z);
            fade *= (float)Math.min(1.0, (dist - .9) / 1.4);
            if (fade <= .02f) continue;
            int a8 = Math.round(255 * fade);
            float rX = rx * c + ux * sn, rY = ry * c + uy * sn, rZ = rz * c + uz * sn;
            float uX = ux * c - rx * sn, uY = uy * c - ry * sn, uZ = uz * c - rz * sn;
            String g = GLYPHS[p.type];
            // one flat colour; drawn a few times with tiny offsets so the shape comes out chubby
            int col = (a8 << 24) | color.rgb(accent, p.life * .017f);
            float t = (p.type == 1 || p.type == 2 || p.type == 8 || p.type == 10) ? .014f : .03f;
            Msdf.chubbyBillboard(ctx, p.type <= 1 ? Msdf.Face.ICONS : Msdf.Face.MEDIUM, g, (float)x, (float)y, (float)z,
                    rX, rY, rZ, uX, uY, uZ, col, t);
        }
        if (!lines) return;
        List<P> crawling = new ArrayList<>();
        for (P p : list) if (p.line != null) crawling.add(p);
        WorldDraw.submit(ctx, WorldDraw.WHITE, (pose, vc) -> {
            for (P p : crawling) {
                float age = p.age + pt, fade = Math.min(1f, Math.min(age / 8f, (p.life - age) / 14f));
                net.minecraft.world.phys.Vec3 from = new net.minecraft.world.phys.Vec3(p.x - cam.x, p.y - cam.y, p.z - cam.z);
                fade *= (float) Math.min(1.0, (from.length() - .7) / 1.2);
                if (fade > .02f) p.line.draw(vc, pose, from, age, fade, at -> color.rgb(accent, p.life * .017f + at / 255f * .22f));
            }
        });
    }
}
