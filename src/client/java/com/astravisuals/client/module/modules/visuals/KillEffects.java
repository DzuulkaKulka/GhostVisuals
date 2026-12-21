package com.astravisuals.client.module.modules.visuals;

import com.astravisuals.AstraMod;
import com.astravisuals.client.gui.KillModelScreen;
import com.astravisuals.client.module.setting.ActionSetting;
import com.astravisuals.client.killeffects.BbModel;
import com.astravisuals.client.module.Category;
import com.astravisuals.client.module.Module;
import com.astravisuals.client.module.modules.player.FakePlayer;
import com.astravisuals.client.module.setting.BooleanSetting;
import com.astravisuals.client.module.setting.ModeSetting;
import com.astravisuals.client.sound.Synth;
import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * A show put on when a player you can see dies. Client side only: a copy of the body stays standing,
 * the chosen character runs up to it, beats it and both disappear.
 */
public class KillEffects extends Module {

    private static final int RUN_TICKS = 10, SWING_TICKS = 10, SWINGS = 3, END_TICK = 44;
    private static final int MAX_SHOWS = 5;
    private static final double RANGE = 48, START = 9, REACH = 1.2;

    private static KillEffects instance;

    private final ModeSetting effect = new ModeSetting("Effect", new String[]{"Pniak Lomot", "My model"}, 0);
    private final BooleanSetting sounds = new BooleanSetting("Sounds", true);

    // identity, not equals: a respawned player keeps the entity id but is a new object
    private final Set<Player> alive = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Set<Entity> hidden = Collections.newSetFromMap(new IdentityHashMap<>());
    private final List<Show> shows = new ArrayList<>();
    private ClientLevel level;
    private BbModel builtIn, own;
    private boolean builtInFailed, ownFailed;
    private int nextId = -74_000_000;

    private static final class Show {
        Body body;
        Vec3 from, to;
        float yaw;
        int age;
    }

    public KillEffects() {
        super("KillEffects", "A show when a player you see dies", Category.VISUALS);
        instance = this;
        add(effect);
        add(sounds);
        add(new ActionSetting("My model", "Add", () -> {
            Minecraft mc = Minecraft.getInstance();
            mc.setScreenAndShow(new KillModelScreen(mc.gui.screen()));
        }));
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
        if (mc.level == null || mc.player == null || model() == null || shows.size() >= MAX_SHOWS) return false;
        level = mc.level;

        Show show = new Show();
        Body body = new Body(level, new GameProfile(UUID.randomUUID(), victim.getGameProfile().name()), ((net.minecraft.client.player.AbstractClientPlayer) victim).getSkin());
        body.setId(nextId--);
        body.snapTo(victim.getX(), victim.getY(), victim.getZ(), victim.getYRot(), 0);
        body.setYHeadRot(victim.getYHeadRot());
        body.setYBodyRot(victim.yBodyRot);
        for (EquipmentSlot slot : EquipmentSlot.values()) body.setItemSlot(slot, victim.getItemBySlot(slot).copy());
        body.copyLayers(victim);
        body.blocksBuilding = false;
        level.addEntity(body);
        show.body = body;

        // come in from the side as seen by the viewer, so the run is visible
        Vec3 target = body.position();
        Vec3 view = target.subtract(mc.player.position()).multiply(1, 0, 1);
        view = view.lengthSqr() < 0.01 ? Vec3.directionFromRotation(0, mc.player.getYRot()) : view.normalize();
        Vec3 side = new Vec3(-view.z, 0, view.x);
        if (!open(target.add(side.scale(4))) && open(target.subtract(side.scale(4)))) side = side.scale(-1);
        show.from = target.add(side.scale(START));
        show.to = target.add(side.scale(REACH));
        show.yaw = (float) Math.toDegrees(Math.atan2(side.x, -side.z));
        shows.add(show);
        return true;
    }

    private boolean open(Vec3 at) {
        BlockPos pos = BlockPos.containing(at.x, at.y + 0.5, at.z);
        return level.getBlockState(pos).getCollisionShape(level, pos).isEmpty();
    }

    private static Vec3 position(Show show, float age) {
        double f = Math.min(1, age / RUN_TICKS);
        return show.from.lerp(show.to, f * (2 - f) * 0.5 + f * 0.5);
    }

    /** @return true once the show is over */
    private boolean tick(Show show) {
        int age = ++show.age;
        Vec3 at = position(show, age);
        Vec3 body = show.body.position().add(0, 1, 0);
        if (age <= RUN_TICKS) {
            level.addParticle(ParticleTypes.CLOUD, at.x, at.y + 0.1, at.z, 0, 0.02, 0);
            if (sounds.get() && (age == 1 || age == 4 || age == 7)) Synth.get("Wood").playAt(at, 1f, 1f);
        }
        int hit = age - RUN_TICKS - SWING_TICKS / 2;
        if (hit >= 0 && hit % SWING_TICKS == 0 && hit / SWING_TICKS < SWINGS) {
            boolean last = hit / SWING_TICKS == SWINGS - 1;
            show.body.animateHurt(0);
            for (int i = 0; i < 12; i++) {
                level.addParticle(ParticleTypes.CRIT, body.x, body.y, body.z,
                        (Math.random() - 0.5) * 0.8, Math.random() * 0.5, (Math.random() - 0.5) * 0.8);
            }
            if (sounds.get()) {
                Synth.get("Wood").playAt(body, 1.5f, last ? 0.6f : 0.85f);
                level.playLocalSound(body.x, body.y, body.z, SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1f, 0.8f, false);
            }
            if (last) {
                poof(show.body.position());
                remove(show.body);
            }
        }
        if (age < END_TICK) return false;
        poof(show.to);
        remove(show.body);
        return true;
    }

    private void poof(Vec3 at) {
        for (int i = 0; i < 24; i++) {
            level.addParticle(ParticleTypes.POOF, at.x + (Math.random() - 0.5) * 0.7, at.y + Math.random() * 1.6,
                    at.z + (Math.random() - 0.5) * 0.7, 0, 0.03, 0);
        }
    }

    public static Path ownModelFile() {
        return FabricLoader.getInstance().getConfigDir().resolve("astravisuals/killeffects/custom.bbmodel");
    }

    /** Checks a .bbmodel, keeps a copy and switches to it. */
    public static void importModel(Path file) throws Exception {
        if (instance == null) return;
        if (Files.size(file) > 8 * 1024 * 1024) throw new IOException("file over 8 MB");
        String text = Files.readString(file);
        BbModel parsed = BbModel.parse(text, "custom");
        Files.createDirectories(ownModelFile().getParent());
        Files.writeString(ownModelFile(), text);
        instance.own = parsed;
        instance.ownFailed = false;
        instance.effect.setIndex(1);
        if (!instance.isEnabled()) instance.setEnabled(true);
    }

    public static void useBuiltIn() {
        if (instance != null) instance.effect.setIndex(0);
    }

    public static boolean usingOwn() {
        return instance != null && instance.effect.getIndex() == 1 && Files.exists(ownModelFile());
    }

    private BbModel model() {
        if (effect.getIndex() == 1) {
            if (own == null && !ownFailed && Files.exists(ownModelFile())) {
                try {
                    own = BbModel.parse(Files.readString(ownModelFile()), "custom");
                } catch (Exception e) {
                    AstraMod.LOGGER.warn("Could not read custom.bbmodel, using the built-in one: {}", e.toString());
                    ownFailed = true;
                }
            }
            if (own != null) return own;
        }
        if (builtIn == null && !builtInFailed) {
            try (InputStream in = KillEffects.class.getResourceAsStream("/assets/astravisuals/killeffects/pniak_lomot.bbmodel")) {
                if (in == null) throw new IOException("model missing from the jar");
                builtIn = BbModel.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8), "pniak_lomot");
            } catch (Exception e) {
                AstraMod.LOGGER.warn("Kill effect model failed to load: {}", e.toString());
                builtInFailed = true;
            }
        }
        return builtIn;
    }

    private void render(LevelRenderContext ctx) {
        if (!isEnabled() || shows.isEmpty()) return;
        BbModel model = model();
        if (model == null) return;
        Minecraft mc = Minecraft.getInstance();
        float partial = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        Vec3 camera = mc.gameRenderer.mainCamera().position();
        String run = model.animation("run"), swing = model.animation("swing");
        for (Show show : shows) {
            float age = show.age + partial;
            Vec3 at = position(show, age);
            boolean running = age < RUN_TICKS;
            float swinging = Math.min(age - RUN_TICKS, SWINGS * SWING_TICKS);
            boolean done = swinging >= SWINGS * SWING_TICKS;
            List<float[]> quads = running ? model.pose(run, age / 20f) : model.pose(swing, done ? 0f : swinging / 20f);
            int light = mc.getEntityRenderDispatcher().getPackedLightCoords(show.body, partial);

            var pose = ctx.poseStack();
            pose.pushPose();
            pose.translate(at.x - camera.x, at.y - camera.y, at.z - camera.z);
            pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180f - show.yaw));
            // a model without that animation still hops while running and lunges on each hit
            if (running && run == null) {
                pose.translate(0, Math.abs(Math.sin(age * 1.6)) * 0.12, 0);
                pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(-14f));
            } else if (!running && swing == null && !done) {
                float t = (swinging % SWING_TICKS) / SWING_TICKS;
                float lean = t < 0.35f ? 18f * t / 0.35f : t < 0.5f ? 18f - 53f * (t - 0.35f) / 0.15f : -35f * (1f - t) * 2f;
                pose.mulPose(com.mojang.math.Axis.XP.rotationDegrees(lean));
            }
            for (int index = 0; index < model.textures().size(); index++) {
                int texture = index;
                ctx.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.entityCutout(model.textures().get(index)), (matrix, vc) -> {
                    for (float[] q : quads) {
                        if ((int) q[23] != texture) continue;
                        for (int i = 0; i < 4; i++) {
                            vc.addVertex(matrix, q[i * 5], q[i * 5 + 1], q[i * 5 + 2])
                                    .setColor(-1)
                                    .setUv(q[i * 5 + 3], q[i * 5 + 4])
                                    .setOverlay(OverlayTexture.NO_OVERLAY)
                                    .setLight(light)
                                    .setNormal(matrix, q[20], q[21], q[22]);
                        }
                    }
                });
            }
            pose.popPose();
        }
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
