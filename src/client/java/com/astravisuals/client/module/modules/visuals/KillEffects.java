package com.astravisuals.client.module.modules.visuals;

import com.astravisuals.client.module.Category;
import com.astravisuals.client.module.Module;
import com.astravisuals.client.module.modules.player.FakePlayer;
import com.astravisuals.client.module.setting.BooleanSetting;
import com.mojang.authlib.GameProfile;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * A farewell for a player you see die. Client side only: a copy of the body stays standing, turns
 * white and glows, wings unfold on its back and carry it up until it fades away.
 */
public class KillEffects extends Module {

    private static final int WHITE_TICKS = 20, WINGS_AT = 14, RISE_AT = 32, FADE_AT = 80, END_TICK = 100;
    private static final int MAX_SHOWS = 5;
    private static final double RANGE = 48, HEIGHT = 6;
    private static final float PIXEL = 0.9375f / 16f;
    private static final int FULL_BRIGHT = 0xF000F0;

    private static final Identifier WHITE = Identifier.fromNamespaceAndPath("astravisuals", "angel/white.png");
    private static final Identifier WING = Identifier.fromNamespaceAndPath("astravisuals", "angel/wing.png");
    private static final Identifier GLOW = Identifier.fromNamespaceAndPath("astravisuals", "angel/glow.png");

    private static KillEffects instance;

    private final BooleanSetting sounds = new BooleanSetting("Sounds", true);

    // identity, not equals: a respawned player keeps the entity id but is a new object
    private final Set<Player> alive = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<Entity> hidden = Collections.newSetFromMap(new IdentityHashMap<>());
    private final List<Show> shows = new ArrayList<>();
    private ClientLevel level;
    private int nextId = -74_000_000;

    private static final class Show {
        Body body;
        Vec3 at;
        float yaw;
        int age;
    }

    public KillEffects() {
        super("KillEffects", "Players you see die turn into angels", Category.VISUALS);
        instance = this;
        add(sounds);
        LevelRenderEvents.COLLECT_SUBMITS.register(this::render);
    }

    public static boolean isBody(Entity entity) {
        return entity instanceof Body;
    }

    /** The real corpse, drawn by the game, would lie on top of our standing copy. */
    public static boolean isHidden(Entity entity) {
        return instance != null && !instance.hidden.isEmpty() && instance.hidden.contains(entity);
    }

    /** The FakePlayer is removed the moment it dies, so it reports its own death. */
    public static void died(Player victim) {
        if (instance != null && instance.isEnabled()) instance.start(victim);
    }

    @Override
    protected void onDisable() {
        clear();
    }

    private void clear() {
        for (Show show : shows) remove(show.body);
        shows.clear();
        alive.clear();
        hidden.clear();
    }

    private static void remove(Body body) {
        if (body != null && !body.isRemoved() && body.level() == Minecraft.getInstance().level) {
            Minecraft.getInstance().level.removeEntity(body.getId(), Entity.RemovalReason.DISCARDED);
        }
    }

    @Override
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != level) {
            clear();
            level = mc.level;
        }
        LocalPlayer self = mc.player;
        if (level == null || self == null) return;

        List<Player> dead = new ArrayList<>();
        for (Player player : level.players()) {
            if (player == self || isBody(player) || FakePlayer.isDummy(player)) continue;
            if (player.isAlive() && !player.isDeadOrDying()) {
                alive.add(player);
                hidden.remove(player);
            } else if (alive.remove(player)) {
                dead.add(player);
            }
        }
        for (Player player : dead) {
            if (!player.isSpectator() && !player.isInvisibleTo(self) && self.distanceToSqr(player) < RANGE * RANGE
                    && self.hasLineOfSight(player) && start(player)) {
                hidden.add(player);
            }
        }
        alive.removeIf(Entity::isRemoved);
        hidden.removeIf(Entity::isRemoved);

        for (Iterator<Show> it = shows.iterator(); it.hasNext(); ) {
            Show show = it.next();
            if (tick(show)) it.remove();
        }
    }

    private boolean start(Player victim) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || shows.size() >= MAX_SHOWS) return false;
        level = mc.level;

        Show show = new Show();
        Body body = new Body(level, new GameProfile(UUID.randomUUID(), victim.getGameProfile().name()), ((net.minecraft.client.player.AbstractClientPlayer) victim).getSkin());
        body.setId(nextId--);
        body.snapTo(victim.getX(), victim.getY(), victim.getZ(), victim.yBodyRot, 0);
        body.setYHeadRot(victim.yBodyRot);
        body.setYBodyRot(victim.yBodyRot);
        for (EquipmentSlot slot : EquipmentSlot.values()) body.setItemSlot(slot, victim.getItemBySlot(slot).copy());
        body.copyLayers(victim);
        body.blocksBuilding = false;
        level.addEntity(body);
        show.body = body;
        show.at = body.position();
        show.yaw = victim.yBodyRot;
        shows.add(show);
        sound(show.at, SoundEvents.BEACON_ACTIVATE, 0.8f, 1.6f);
        return true;
    }

    private void sound(Vec3 at, SoundEvent event, float volume, float pitch) {
        if (sounds.get()) level.playLocalSound(at.x, at.y + 1, at.z, event, SoundSource.PLAYERS, volume, pitch, false);
    }

    private static float smooth(float from, float to, float age) {
        float f = Math.max(0, Math.min(1, (age - from) / (to - from)));
        return f * f * (3 - 2 * f);
    }

    /** Blocks above the place of death: slow at first, then faster. */
    private static double lift(float age) {
        double f = Math.max(0, (age - RISE_AT) / (double) (END_TICK - RISE_AT));
        return 0.25 * smooth(WHITE_TICKS, RISE_AT, age) + HEIGHT * Math.pow(f, 1.7);
    }

    private void sparks(Vec3 at, int count, double spread, double speed) {
        for (int i = 0; i < count; i++) {
            level.addParticle(ParticleTypes.END_ROD,
                    at.x + (Math.random() - 0.5) * spread, at.y + (Math.random() - 0.5) * spread, at.z + (Math.random() - 0.5) * spread,
                    (Math.random() - 0.5) * speed, (Math.random() - 0.5) * speed, (Math.random() - 0.5) * speed);
        }
    }

    /** @return true once the show is over */
    private boolean tick(Show show) {
        int age = ++show.age;
        Vec3 middle = show.at.add(0, 1 + lift(age), 0);
        if (age == WHITE_TICKS) remove(show.body);
        if (age == WINGS_AT) sound(show.at, SoundEvents.AMETHYST_BLOCK_CHIME, 2f, 0.8f);
        if (age > WINGS_AT && age < FADE_AT && age % 3 == 0) sparks(middle.add(0, -0.6, 0), 2, 0.8, 0.03);
        if (age >= RISE_AT && age < FADE_AT && age % 12 == 0) {
            sound(middle, SoundEvents.AMETHYST_BLOCK_CHIME, 2f, 1f + (age - RISE_AT) / 60f);
        }
        if (age == END_TICK - 6) {
            sparks(middle, 40, 0.6, 0.35);
            sound(middle, SoundEvents.FIREWORK_ROCKET_TWINKLE, 1.5f, 1.3f);
        }
        if (age < END_TICK) return false;
        remove(show.body);
        return true;
    }

    private void render(LevelRenderContext ctx) {
        if (!isEnabled() || shows.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 camera = mc.gameRenderer.mainCamera().position();
        for (Show show : shows) {
            float age = show.age + partial;
            float white = smooth(1, WHITE_TICKS, age);
            float fade = 1 - smooth(FADE_AT, END_TICK, age);
            float open = smooth(WINGS_AT, RISE_AT, age);
            float pulse = 0.85f + 0.15f * (float) Math.sin(age * 0.35f);
            float spread = 28 * smooth(WHITE_TICKS, RISE_AT + 12, age);
            double y = show.at.y + lift(age);

            var pose = ctx.poseStack();

            // soft aura, always facing the camera
            pose.pushPose();
            pose.translate(show.at.x - camera.x, y + 1 - camera.y, show.at.z - camera.z);
            pose.mulPose(mc.gameRenderer.mainCamera().rotation());
            float flash = smooth(END_TICK - 12, END_TICK - 5, age) * (1 - smooth(END_TICK - 5, END_TICK, age));
            float radius = 1.1f + 0.5f * open + 1.4f * flash;
            int aura = argb(Math.max(0.42f * white * pulse * fade, 0.9f * flash), 0xFFF6D8);
            ctx.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(GLOW), (m, vc) -> {
                vertex(vc, m, -radius, -radius, 0, 0, 1, aura);
                vertex(vc, m, radius, -radius, 0, 1, 1, aura);
                vertex(vc, m, radius, radius, 0, 1, 0, aura);
                vertex(vc, m, -radius, radius, 0, 0, 0, aura);
            });
            pose.popPose();

            pose.pushPose();
            pose.translate(show.at.x - camera.x, y - camera.y, show.at.z - camera.z);
            pose.mulPose(Axis.YP.rotationDegrees(-show.yaw));
            pose.scale(PIXEL, PIXEL, PIXEL);

            float alpha = white * fade;
            // head, looking up as it leaves
            part(ctx, pose, 0, 24, 0, -22 * open, 0, -4, 0, -4, 4, 8, 4, alpha, pulse);
            part(ctx, pose, 0, 12, 0, 0, 0, -4, 0, -2, 4, 12, 2, alpha, pulse);
            part(ctx, pose, 5, 22, 0, 0, spread, -1, -10, -2, 3, 2, 2, alpha, pulse);
            part(ctx, pose, -5, 22, 0, 0, -spread, -3, -10, -2, 1, 2, 2, alpha, pulse);
            part(ctx, pose, 2, 12, 0, 10 * open, 0, -2, -12, -2, 2, 0, 2, alpha, pulse);
            part(ctx, pose, -2, 12, 0, 16 * open, 0, -2, -12, -2, 2, 0, 2, alpha, pulse);

            if (open > 0) {
                float beat = (float) Math.sin(Math.max(0, age - RISE_AT) * 0.42f) * smooth(RISE_AT - 4, RISE_AT + 6, age);
                wing(ctx, pose, 1, open, beat, fade);
                wing(ctx, pose, -1, open, beat, fade);
                halo(ctx, pose, argb(open * fade, 0xFFE27A), age);
            }
            pose.popPose();
        }
    }

    /**
     * One white body part hinged at (px, py, pz), with a faint second shell around it as the glow.
     * The solid layer is a little larger than the body and its armour, so it covers both.
     */
    private static void part(LevelRenderContext ctx, PoseStack pose, float px, float py, float pz, float tilt, float roll,
                             float x0, float y0, float z0, float x1, float y1, float z1, float alpha, float pulse) {
        pose.pushPose();
        pose.translate(px, py, pz);
        pose.mulPose(Axis.ZP.rotationDegrees(roll));
        pose.mulPose(Axis.XP.rotationDegrees(tilt));
        box(ctx, pose, x0, y0, z0, x1, y1, z1, 1.15f, alpha, 0xFFFFFF);
        box(ctx, pose, x0, y0, z0, x1, y1, z1, 2.1f, alpha * 0.22f * pulse, 0xFFF1C4);
        pose.popPose();
    }

    private static void box(LevelRenderContext ctx, PoseStack pose, float x0, float y0, float z0, float x1, float y1, float z1,
                            float grow, float alpha, int rgb) {
        if (alpha < 0.01f) return;
        float ax = x0 - grow, ay = y0 - grow, az = z0 - grow, bx = x1 + grow, by = y1 + grow, bz = z1 + grow;
        float[][] faces = {
                {ax, by, az, ax, by, bz, bx, by, bz, bx, by, az, 1f},
                {ax, ay, az, bx, ay, az, bx, ay, bz, ax, ay, bz, 0.86f},
                {ax, ay, bz, bx, ay, bz, bx, by, bz, ax, by, bz, 0.97f},
                {bx, ay, az, ax, ay, az, ax, by, az, bx, by, az, 0.97f},
                {bx, ay, bz, bx, ay, az, bx, by, az, bx, by, bz, 0.92f},
                {ax, ay, az, ax, ay, bz, ax, by, bz, ax, by, az, 0.92f}};
        ctx.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(WHITE), (m, vc) -> {
            for (float[] q : faces) {
                int color = argb(alpha, shade(rgb, q[12]));
                for (int i = 0; i < 4; i++) vertex(vc, m, q[i * 3], q[i * 3 + 1], q[i * 3 + 2], i == 1 || i == 2 ? 1 : 0, i > 1 ? 1 : 0, color);
            }
        });
    }

    /** A feathered wing in two halves; the outer half bends further on every beat. side is 1 or -1. */
    private static void wing(LevelRenderContext ctx, PoseStack pose, int side, float open, float beat, float fade) {
        float width = 32 * (0.25f + 0.75f * open), top = 32, bottom = 0;
        float sweep = 62 - 40 * open + 24 * beat;          // degrees behind the back
        float bend = 34 * (1 - open) + 20 * beat;
        pose.pushPose();
        pose.translate(side * 1.5f, 0, -3.6f);
        pose.mulPose(Axis.YP.rotationDegrees(side * sweep));
        int color = argb(open * fade, 0xFFFFFF);
        for (int half = 0; half < 2; half++) {
            float x = side * width / 2, u = half * 0.5f;
            ctx.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.eyes(WING), (m, vc) -> {
                vertex(vc, m, 0, bottom, 0, u, 1, color);
                vertex(vc, m, x, bottom, 0, u + 0.5f, 1, color);
                vertex(vc, m, x, top, 0, u + 0.5f, 0, color);
                vertex(vc, m, 0, top, 0, u, 0, color);
                // the other winding: this layer culls back faces, and the wing is seen from both sides
                vertex(vc, m, 0, top, 0, u, 0, color);
                vertex(vc, m, x, top, 0, u + 0.5f, 0, color);
                vertex(vc, m, x, bottom, 0, u + 0.5f, 1, color);
                vertex(vc, m, 0, bottom, 0, u, 1, color);
            });
            pose.translate(x, 0, 0);
            pose.mulPose(Axis.YP.rotationDegrees(side * bend));
        }
        pose.popPose();
    }

    private static void halo(LevelRenderContext ctx, PoseStack pose, int color, float age) {
        pose.pushPose();
        pose.translate(0, 36.5f + 0.4f * (float) Math.sin(age * 0.2f), -0.5f);
        ctx.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.eyes(WHITE), (m, vc) -> {
            for (int i = 0; i < 20; i++) {
                double a = Math.PI * 2 * i / 20, b = Math.PI * 2 * (i + 1) / 20;
                float[][] q = {
                        {(float) Math.cos(a) * 3.6f, (float) Math.sin(a) * 3.6f},
                        {(float) Math.cos(b) * 3.6f, (float) Math.sin(b) * 3.6f},
                        {(float) Math.cos(b) * 5f, (float) Math.sin(b) * 5f},
                        {(float) Math.cos(a) * 5f, (float) Math.sin(a) * 5f}};
                // both windings, so the ring shows from below and from above
                for (int k : new int[]{0, 1, 2, 3, 3, 2, 1, 0}) vertex(vc, m, q[k][0], 0, q[k][1], 0.5f, 0.5f, color);
            }
        });
        pose.popPose();
    }

    private static int argb(float alpha, int rgb) {
        return (int) (Math.max(0, Math.min(1, alpha)) * 255) << 24 | rgb;
    }

    private static int shade(int rgb, float by) {
        return (int) ((rgb >> 16 & 255) * by) << 16 | (int) ((rgb >> 8 & 255) * by) << 8 | (int) ((rgb & 255) * by);
    }

    private static void vertex(VertexConsumer vc, PoseStack.Pose m, float x, float y, float z, float u, float v, int color) {
        vc.addVertex(m, x, y, z).setColor(color).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(FULL_BRIGHT).setNormal(m, 0, 1, 0);
    }

    /** The victim left standing: same look, but nothing can touch it. */
    private static final class Body extends RemotePlayer {
        private final PlayerSkin skin;

        private Body(ClientLevel level, GameProfile profile, PlayerSkin skin) {
            super(level, profile);
            this.skin = skin;
        }

        private void copyLayers(Player victim) {
            getEntityData().set(DATA_PLAYER_MODE_CUSTOMISATION, victim.getEntityData().get(DATA_PLAYER_MODE_CUSTOMISATION));
        }

        @Override
        public PlayerSkin getSkin() {
            return skin;
        }

        @Override
        public boolean shouldShowName() {
            return false;
        }

        @Override
        public boolean isPickable() {
            return false;
        }

        @Override
        public boolean isPushable() {
            return false;
        }

        @Override
        public void push(Entity entity) {
        }

        @Override
        protected void pushEntities() {
        }
    }
}
