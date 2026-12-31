package com.ghostvisuals.client.module.modules.visuals;

import com.ghostvisuals.client.module.Category;
import com.ghostvisuals.client.module.Module;
import com.ghostvisuals.client.module.modules.player.FakePlayer;
import com.ghostvisuals.client.gui.Theme;
import com.ghostvisuals.client.module.setting.BooleanSetting;
import com.ghostvisuals.client.module.setting.ColorSetting;
import com.ghostvisuals.client.module.setting.ModeSetting;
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
 * A farewell for a player you see die. Client side only, in one of several kinds: an angel carries
 * the body away, lightning strikes it, a ghost leaves it, it goes limp and flies (see Ragdoll), a
 * chess bishop takes its square (see BishopStrike), or Tung Tung Tung Sahur bats it away (see SahurStrike).
 */
public class KillEffects extends Module {

    private static final int WHITE_TICKS = 20, WINGS_AT = 14, RISE_AT = 32, FADE_AT = 80, END_TICK = 100;
    private static final int MAX_SHOWS = 5;
    private static final double RANGE = 48, HEIGHT = 6;
    private static final float PIXEL = 0.9375f / 16f;
    private static final int FULL_BRIGHT = 0xF000F0;

    private static final Identifier WHITE = Identifier.fromNamespaceAndPath("ghostvisuals", "angel/white.png");
    private static final Identifier WING = Identifier.fromNamespaceAndPath("ghostvisuals", "angel/wing.png");
    private static final Identifier GLOW = Identifier.fromNamespaceAndPath("ghostvisuals", "angel/glow.png");

    private static final Identifier ECHO = logo("echo"), GHOST = logo("body"), SHADE = logo("shade"), FACE = logo("face");
    private static final int ANGEL = 0, LIGHTNING = 1, SPIRIT = 2, RAGDOLL = 3, RANDOM = 4, BISHOP = 5, SAHUR = 6;
    private static final int STRIKE_AT = 3, LIGHTNING_END = 30, SPIRIT_AT = 6, SPIRIT_END = 75, LIMP_FADE = 100, LIMP_END = 120;

    private static KillEffects instance;

    // configs keep the number of the effect, so new ones go to the end
    private final ModeSetting effect = new ModeSetting("Effect",
            new String[]{"Angel", "Lightning", "Ghost", "Ragdoll", "Random", "Bishop", "Tung Tung Tung Sahur"}, ANGEL)
            .listed("Angel", "Ghost", "Lightning", "Bishop", "Ragdoll", "Tung Tung Tung Sahur", "Random").lineAbove(6);

    /** The picked colour, or the part's own colour while none is picked. */
    private static int tinted(int fallback) {
        return instance == null ? fallback : instance.tint.rgb(fallback, 0);
    }

    private static Identifier logo(String name) {
        return Identifier.fromNamespaceAndPath("ghostvisuals", "textures/logo/" + name + ".png");
    }

    private final ColorSetting tint = new ColorSetting("Color");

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
        int kind;
        Ragdoll ragdoll;
        BishopStrike bishop;
        SahurStrike sahur;
        long seed;
    }

    public KillEffects() {
        super("KillEffects", "Effects when a player you see dies", Category.VISUALS);
        instance = this;
        add(effect);
        add(tint.showWhen(() -> effect.getIndex() != RAGDOLL));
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
        level = null;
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
        show.kind = effect.getIndex();
        if (show.kind == RANDOM) {
            int any = (int) (Math.random() * (effect.count() - 1));
            show.kind = any < RANDOM ? any : any + 1;
        }
        show.at = victim.position();
        show.yaw = victim.yBodyRot;
        show.seed = (long) (Math.random() * Long.MAX_VALUE);
        var skin = ((net.minecraft.client.player.AbstractClientPlayer) victim).getSkin();
        if (show.kind == RAGDOLL) {
            Vec3 away = victim.position().subtract(mc.player.position()).multiply(1, 0, 1);
            away = away.lengthSqr() < 1e-4 ? Vec3.ZERO : away.normalize();
            show.ragdoll = limp(show, victim, skin, away, 0.1, 0.66);
            shows.add(show);
            sound(show.at, SoundEvents.WIND_CHARGE_BURST.value(), 1f, 0.9f);
            return true;
        }
        Body body = new Body(level, new GameProfile(UUID.randomUUID(), victim.getGameProfile().name()), skin);
        body.setId(nextId--);
        body.snapTo(victim.getX(), victim.getY(), victim.getZ(), victim.yBodyRot, 0);
        body.setYHeadRot(victim.yBodyRot);
        body.setYBodyRot(victim.yBodyRot);
        for (EquipmentSlot slot : EquipmentSlot.values()) body.setItemSlot(slot, victim.getItemBySlot(slot).copy());
        body.copyLayers(victim);
        body.blocksBuilding = false;
        level.addEntity(body);
        show.body = body;
        shows.add(show);
        if (show.kind == BISHOP) {
            show.bishop = new BishopStrike(level, show.at, mc.player.position());
            sound(show.at, SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 1.5f, 0.6f);
        }
        if (show.kind == SAHUR) {
            show.sahur = new SahurStrike(level, show.at, mc.player.position());
            sound(show.at, SoundEvents.CHICKEN_EGG, 1.6f, 0.7f);
        }
        if (show.kind == ANGEL) sound(show.at, SoundEvents.BEACON_ACTIVATE, 0.8f, 1.6f);
        return true;
    }

    private static Ragdoll limp(Show show, Player from, PlayerSkin skin, Vec3 away, double force, double rise) {
        return new Ragdoll(show.at, show.yaw, skin,
                from.getItemBySlot(EquipmentSlot.HEAD).copy(), from.getItemBySlot(EquipmentSlot.CHEST).copy(),
                from.getItemBySlot(EquipmentSlot.LEGS).copy(), from.getItemBySlot(EquipmentSlot.FEET).copy(), away, force, rise);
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

    private void burst(net.minecraft.core.particles.SimpleParticleType type, Vec3 at, int count, double spread, double speed) {
        for (int i = 0; i < count; i++) {
            level.addParticle(type,
                    at.x + (Math.random() - 0.5) * spread, at.y + (Math.random() - 0.5) * spread, at.z + (Math.random() - 0.5) * spread,
                    (Math.random() - 0.5) * speed, (Math.random() - 0.5) * speed, (Math.random() - 0.5) * speed);
        }
    }

    private boolean tickLightning(Show show, int age) {
        Vec3 middle = show.at.add(0, 1, 0);
        if (age == STRIKE_AT) {
            sound(show.at, SoundEvents.LIGHTNING_BOLT_THUNDER, 3f, 1f);
            sound(show.at, SoundEvents.LIGHTNING_BOLT_IMPACT, 2f, 1f);
            burst(ParticleTypes.ELECTRIC_SPARK, middle, 60, 0.8, 1.4);
        }
        if (age > STRIKE_AT && age < 14) burst(ParticleTypes.ELECTRIC_SPARK, middle, 6, 1.0, 0.3);
        if (age == 14) {
            remove(show.body);
            burst(ParticleTypes.LARGE_SMOKE, middle, 30, 0.9, 0.05);
            burst(ParticleTypes.POOF, middle, 15, 0.7, 0.1);
        }
        return age >= LIGHTNING_END;
    }

    private boolean tickSpirit(Show show, int age) {
        if (age == SPIRIT_AT) {
            sound(show.at, SoundEvents.SOUL_ESCAPE.value(), 2f, 1f);
            sound(show.at, SoundEvents.ALLAY_AMBIENT_WITHOUT_ITEM, 1.5f, 0.8f);
        }
        if (age == 18) {
            remove(show.body);
            burst(ParticleTypes.POOF, show.at.add(0, 0.9, 0), 25, 0.9, 0.08);
        }
        Vec3 ghost = show.at.add(0, ghostHeight(age), 0);
        if (age > SPIRIT_AT && age < SPIRIT_END - 12 && age % 3 == 0) burst(ParticleTypes.SOUL, ghost.add(0, -0.5, 0), 1, 0.4, 0.02);
        if (age == SPIRIT_END - 4) burst(ParticleTypes.END_ROD, ghost, 24, 0.5, 0.25);
        return age >= SPIRIT_END;
    }

    private static double ghostHeight(float age) {
        double f = Math.max(0, (age - SPIRIT_AT) / (double) (SPIRIT_END - SPIRIT_AT));
        return 1.1 + 0.9 * smooth(SPIRIT_AT, 22, age) + 3.2 * Math.pow(f, 1.8);
    }

    private boolean tickRagdoll(Show show, int age) {
        if (show.ragdoll.tick(level)) sound(show.ragdoll.middle(), SoundEvents.PLAYER_BIG_FALL, 1.5f, 0.8f);
        if (age < LIMP_END) return false;
        burst(ParticleTypes.POOF, show.ragdoll.middle(), 25, 1.2, 0.06);
        return true;
    }

    private boolean tickBishop(Show show, int age) {
        if (age == 2) sound(show.at, SoundEvents.TRIDENT_RIPTIDE_3.value(), 1.6f, 1.25f);
        if (age < BishopStrike.HIT_AT && age > 1) {
            burst(ParticleTypes.CLOUD, show.bishop.middle(age), 1, 0.4, 0.04);
        }
        if (age == BishopStrike.HIT_AT) {
            show.ragdoll = limp(show, show.body, show.body.getSkin(), show.bishop.direction(), 0.62, 0.56);
            remove(show.body);
            Vec3 middle = show.at.add(0, 1.1, 0);
            sound(show.at, SoundEvents.MACE_SMASH_GROUND_HEAVY, 1.8f, 1.05f);
            sound(show.at, SoundEvents.PLAYER_ATTACK_CRIT, 2f, 0.8f);
            burst(ParticleTypes.CRIT, middle, 45, 0.7, 1.3);
            burst(ParticleTypes.POOF, middle, 7, 0.8, 0.25);
        }
        // the piece is put down on the square it took
        if (age == BishopStrike.STAND_AT) {
            sound(show.at, SoundEvents.WOOD_PLACE, 2f, 0.55f);
            burst(ParticleTypes.POOF, show.at.add(0, 0.1, 0), 7, 1.4, 0.08);
        }
        if (age == BishopStrike.END - 3) burst(ParticleTypes.END_ROD, show.at.add(0, 1, 0), 18, 0.8, 0.15);
        return age > BishopStrike.HIT_AT && tickRagdoll(show, age - BishopStrike.HIT_AT);
    }

    private boolean tickSahur(Show show, int age) {
        if (age == 1) burst(ParticleTypes.POOF, show.sahur.standing(age).add(0, 0.4, 0), 14, 0.9, 0.08);
        // tung, tung, tung
        if (age == SahurStrike.STEP_1 || age == SahurStrike.STEP_2 || age == SahurStrike.STEP_3) {
            Vec3 foot = show.sahur.standing(age);
            sound(foot, SoundEvents.NOTE_BLOCK_BASEDRUM.value(), 3f, 0.75f);
            sound(foot, SoundEvents.WOOD_HIT, 2f, 0.6f);
            burst(ParticleTypes.POOF, foot.add(0, 0.1, 0), 5, 0.7, 0.05);
        }
        if (age == SahurStrike.HIT_AT - 3) sound(show.at, SoundEvents.PLAYER_ATTACK_SWEEP, 1.8f, 0.7f);
        if (age == SahurStrike.HIT_AT) {
            show.ragdoll = limp(show, show.body, show.body.getSkin(), show.sahur.direction(), 0.78, 0.62);
            remove(show.body);
            Vec3 middle = show.at.add(0, 1.4, 0);
            sound(show.at, SoundEvents.MACE_SMASH_GROUND_HEAVY, 1.6f, 1.15f);
            sound(show.at, SoundEvents.PLAYER_ATTACK_CRIT, 2f, 0.7f);
            sound(show.at, SoundEvents.WOOD_BREAK, 2f, 0.7f);
            burst(ParticleTypes.CRIT, middle, 45, 0.6, 1.4);
            burst(ParticleTypes.POOF, middle, 7, 0.7, 0.25);
        }
        if (age == SahurStrike.END - 2) burst(ParticleTypes.POOF, show.sahur.standing(age).add(0, 1, 0), 24, 1.2, 0.06);
        return age > SahurStrike.HIT_AT && tickRagdoll(show, age - SahurStrike.HIT_AT);
    }

    /** @return true once the show is over */
    private boolean tick(Show show) {
        int age = ++show.age;
        if (show.kind == RAGDOLL) return tickRagdoll(show, age);
        if (show.kind == BISHOP) return tickBishop(show, age);
        if (show.kind == SAHUR) return tickSahur(show, age);
        if (show.kind == LIGHTNING) {
            boolean over = tickLightning(show, age);
            if (over) remove(show.body);
            return over;
        }
        if (show.kind == SPIRIT) {
            boolean over = tickSpirit(show, age);
            if (over) remove(show.body);
            return over;
        }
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
            if (show.kind == RAGDOLL) {
                show.ragdoll.render(ctx, partial, 1 - smooth(LIMP_FADE, LIMP_END, age));
                continue;
            }
            if (show.kind == BISHOP) {
                float limp = age - BishopStrike.HIT_AT;
                if (show.ragdoll != null) show.ragdoll.render(ctx, partial, 1 - smooth(LIMP_FADE, LIMP_END, limp));
                show.bishop.render(ctx, age, tinted(0xFFFFFF), !tint.isAuto());
                continue;
            }
            if (show.kind == SAHUR) {
                float limp = age - SahurStrike.HIT_AT;
                if (show.ragdoll != null) show.ragdoll.render(ctx, partial, 1 - smooth(LIMP_FADE, LIMP_END, limp));
                show.sahur.render(ctx, age, tint.isAuto() ? 0xFFFFFF : Theme.mix(0xFFFFFFFF, 0xFF000000 | tinted(0xFFFFFF), 0.6f) & 0xFFFFFF);
                continue;
            }
            if (show.kind == LIGHTNING) {
                lightning(ctx, show, age, camera);
                continue;
            }
            if (show.kind == SPIRIT) {
                spirit(ctx, show, age, camera);
                continue;
            }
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
            int aura = argb(Math.max(0.42f * white * pulse * fade, 0.9f * flash), tinted(0xFFF6D8));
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
                halo(ctx, pose, argb(open * fade, tinted(0xFFE27A)), age);
            }
            pose.popPose();
        }
    }

    /** A jagged bolt from high above: a white core inside two blue shells, flickering, plus a flash at the feet. */
    private static void lightning(LevelRenderContext ctx, Show show, float age, Vec3 camera) {
        if (age < STRIKE_AT || age > 16) return;
        float fade = 1 - smooth(10, 16, age);
        // a new shape every two ticks makes it flicker
        java.util.Random random = new java.util.Random(show.seed + (int) age / 2);
        List<float[]> segments = new ArrayList<>();
        float x = 0, z = 0, y = 0;
        for (int i = 0; i < 16; i++) {
            float ny = y + 1.6f + random.nextFloat() * 0.8f;
            float nx = x + (random.nextFloat() - 0.5f) * 1.5f, nz = z + (random.nextFloat() - 0.5f) * 1.5f;
            segments.add(new float[]{x, y, z, nx, ny, nz, 1f});
            if (i > 1 && random.nextInt(3) == 0) {
                float bx = nx, by = ny, bz = nz;
                float dx = (random.nextFloat() - 0.5f) * 2.4f, dz = (random.nextFloat() - 0.5f) * 2.4f;
                for (int k = 0; k < 3; k++) {
                    float cx = bx + dx + (random.nextFloat() - 0.5f), cy = by - random.nextFloat(), cz = bz + dz + (random.nextFloat() - 0.5f);
                    segments.add(new float[]{bx, by, bz, cx, cy, cz, 0.45f - 0.1f * k});
                    bx = cx;
                    by = cy;
                    bz = cz;
                }
            }
            x = nx;
            y = ny;
            z = nz;
        }
        var pose = ctx.poseStack();
        pose.pushPose();
        pose.translate(show.at.x - camera.x, show.at.y - camera.y, show.at.z - camera.z);
        ctx.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.lightning(), (m, vc) -> {
            float[][] layers = {{0.05f, 1f, 0xFFFFFF}, {0.14f, 0.45f, 0x9CC4FF}, {0.32f, 0.16f, 0x5A78FF}};
            for (float[] layer : layers) {
                int color = argb(layer[1] * fade, layer[1] < 1f ? tinted((int) layer[2]) : (int) layer[2]);
                for (float[] s : segments) {
                    float r = layer[0] * s[6];
                    float[][] c = {{-r, -r}, {r, -r}, {r, r}, {-r, r}};
                    for (int i = 0; i < 4; i++) {
                        float[] a = c[i], b = c[(i + 1) % 4];
                        float[][] q = {{s[0] + a[0], s[1], s[2] + a[1]}, {s[0] + b[0], s[1], s[2] + b[1]},
                                {s[3] + b[0], s[4], s[5] + b[1]}, {s[3] + a[0], s[4], s[5] + a[1]}};
                        for (int k : new int[]{0, 1, 2, 3, 3, 2, 1, 0}) vc.addVertex(m, q[k][0], q[k][1], q[k][2]).setColor(color);
                    }
                }
            }
        });
        float flash = 1 - smooth(STRIKE_AT, 14, age);
        billboard(ctx, pose, 0, 1, 0, 3.2f, 3.2f, GLOW, argb(0.85f * flash, tinted(0xBBD4FF)));
        pose.popPose();
    }

    /** The Ghost mark rising out of the body, swaying, in the theme colour. */
    private static void spirit(LevelRenderContext ctx, Show show, float age, Vec3 camera) {
        if (age < SPIRIT_AT) return;
        float alpha = smooth(SPIRIT_AT, SPIRIT_AT + 8, age) * (1 - smooth(SPIRIT_END - 14, SPIRIT_END, age));
        float size = 0.45f + 0.75f * smooth(SPIRIT_AT, 22, age);
        float sway = (float) Math.sin(age * 0.17f);
        var right = Minecraft.getInstance().gameRenderer.mainCamera().leftVector();
        float side = sway * 0.35f * smooth(16, 30, age);
        var pose = ctx.poseStack();
        pose.pushPose();
        pose.translate(show.at.x - camera.x + right.x() * side, show.at.y + ghostHeight(age) - camera.y,
                show.at.z - camera.z + right.z() * side);
        int accent = tinted(Theme.highlight() & 0xFFFFFF);
        billboard(ctx, pose, 0, 0, 0, size * 1.6f, size * 1.6f, GLOW, argb(0.45f * alpha, accent));
        pose.mulPose(Minecraft.getInstance().gameRenderer.mainCamera().rotation());
        pose.mulPose(Axis.ZP.rotationDegrees(sway * 9));
        // each layer a hair closer to the camera, so they do not fight
        quad(ctx, pose, (float) Math.sin((age - 6) * 0.17f) * 0.12f - 0.05f, -0.16f, -0.02f, size, size, ECHO, argb(alpha * 0.7f, accent));
        quad(ctx, pose, 0, 0, 0, size, size, GHOST, argb(alpha, 0xFFFFFF));
        quad(ctx, pose, 0, 0, 0.004f, size, size, SHADE, argb(alpha, accent));
        quad(ctx, pose, 0, 0, 0.008f, size, size, FACE, argb(alpha, 0xFFFFFF));
        pose.popPose();
    }

    private static void billboard(LevelRenderContext ctx, PoseStack pose, float x, float y, float z, float w, float h,
                                  Identifier texture, int color) {
        pose.pushPose();
        pose.translate(x, y, z);
        pose.mulPose(Minecraft.getInstance().gameRenderer.mainCamera().rotation());
        quad(ctx, pose, 0, 0, 0, w, h, texture, color);
        pose.popPose();
    }

    /** A textured rectangle of half size w by h around (x, y, z). */
    private static void quad(LevelRenderContext ctx, PoseStack pose, float x, float y, float z, float w, float h,
                             Identifier texture, int color) {
        ctx.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.entityTranslucentEmissive(texture), (m, vc) -> {
            vertex(vc, m, x - w, y - h, z, 0, 1, color);
            vertex(vc, m, x + w, y - h, z, 1, 1, color);
            vertex(vc, m, x + w, y + h, z, 1, 0, color);
            vertex(vc, m, x - w, y + h, z, 0, 0, color);
        });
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
