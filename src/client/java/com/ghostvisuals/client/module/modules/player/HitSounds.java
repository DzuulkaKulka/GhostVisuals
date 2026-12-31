package com.ghostvisuals.client.module.modules.player;

import com.ghostvisuals.client.gui.HitSoundsScreen;
import com.ghostvisuals.client.module.Category;
import com.ghostvisuals.client.module.Module;
import com.ghostvisuals.client.module.setting.ActionSetting;
import com.ghostvisuals.client.module.setting.BooleanSetting;
import com.ghostvisuals.client.module.setting.ModeSetting;
import com.ghostvisuals.client.module.setting.NumberSetting;
import com.ghostvisuals.client.sound.Clip;
import com.ghostvisuals.client.sound.CustomSounds;
import com.ghostvisuals.client.sound.Synth;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Your own sounds for hits (normal, critical, sweeping) and kills, with the game's own ones muted if you like. */
public class HitSounds extends Module {

    public enum Kind { NORMAL, CRIT, SWEEP }

    private static final String VANILLA = "Vanilla", CUSTOM = "Custom";
    private static final String[] OPTIONS = {VANILLA, "Bell", "Bubble", "Pop", "Click", "Coin", "Wood", CUSTOM};
    private static final String[] KILL_OPTIONS = {"None", "Level up", "Bell", "Bubble", "Pop", "Click", "Coin", "Wood", CUSTOM};
    private static final int KILL = 3;
    /** How long after a hit its sounds may still arrive from the server, and how long a victim counts as yours. */
    private static final long LATE = 1300, MINE = 6000;

    private static HitSounds instance;

    private final ModeSetting[] modes = {
            new ModeSetting("Normal hit", OPTIONS, 3),
            new ModeSetting("Crit", OPTIONS, 1),
            new ModeSetting("Sweep", OPTIONS, 2),
            new ModeSetting("Kill", KILL_OPTIONS, 0)};
    private final BooleanSetting mute = new BooleanSetting("Mute Minecraft sounds", true);
    private final NumberSetting volume = new NumberSetting("Volume", 100, 10, 200, 5, "%").asPercent(100f);
    private final int[] heard = {-1, -1, -1, -1};
    private long muteUntil;

    /** Something you have hit lately. */
    private static final class Struck {
        long at, muteUntil;
    }

    private final Map<LivingEntity, Struck> struck = new IdentityHashMap<>();
    /** Where you were in the last moments: the server plays your sounds where it saw you, a little late. */
    private final Vec3[] trail = new Vec3[30];
    private int step;

    public HitSounds() {
        super("HitSounds", "Your own sounds for hits, crits, sweeps and kills", Category.PLAYER);
        instance = this;
        for (ModeSetting mode : modes) add(mode);
        add(mute);
        add(volume);
        add(new ActionSetting("Custom sounds", "Open", () -> {
            Minecraft mc = Minecraft.getInstance();
            mc.gui.setScreen(new HitSoundsScreen(mc.gui.screen()));
        }));
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (level.isClientSide() && player == Minecraft.getInstance().player && entity instanceof LivingEntity living
                    && !FakePlayer.isDummy(entity)) {
                hit(kindOf(Minecraft.getInstance().player), living);
            }
            return InteractionResult.PASS;
        });
    }

    @Override
    protected void onEnable() {
        CustomSounds.ensureLoaded();
        for (int i = 0; i < modes.length; i++) heard[i] = modes[i].getIndex();
    }

    @Override
    protected void onDisable() {
        forget();
    }

    private void forget() {
        struck.clear();
        java.util.Arrays.fill(trail, null);
        muteUntil = 0;
    }

    @Override
    public void onTick() {
        kills();
        // picking a sound in the menu plays it once
        for (int i = 0; i < modes.length; i++) {
            if (heard[i] == modes[i].getIndex()) continue;
            heard[i] = modes[i].getIndex();
            Clip clip = clipFor(i);
            if (clip != null) clip.play(volume.get() / 100f, 1f);
        }
    }

    private void kills() {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            forget();
            return;
        }
        trail[step++ % trail.length] = player.position();
        if (struck.isEmpty()) return;
        long now = System.currentTimeMillis();
        List<LivingEntity> dead = new ArrayList<>();
        for (var it = struck.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            LivingEntity target = e.getKey();
            if (now - e.getValue().at > MINE || target.level() != player.level()) it.remove();
            else if (target.isDeadOrDying()) dead.add(target);
            else if (target.isRemoved()) it.remove();
        }
        for (LivingEntity target : dead) killed(target);
    }

    /** Plays the kill sound, once for every victim. */
    public static void killed(LivingEntity target) {
        HitSounds module = instance;
        if (module == null || !module.isEnabled() || module.struck.remove(target) == null) return;
        Clip clip = module.clipFor(KILL);
        if (clip != null) clip.play(module.volume.get() / 100f, 1f);
    }

    public static Kind kindOf(LocalPlayer player) {
        boolean charged = player.getAttackStrengthScale(0.5f) > 0.9f;
        if (charged && player.fallDistance > 0 && !player.onGround() && !player.onClimbable() && !player.isInWater()
                && !player.isSprinting() && !player.isPassenger()) {
            return Kind.CRIT;
        }
        if (charged && player.onGround() && !player.isSprinting() && player.getMainHandItem().is(ItemTags.SWORDS)
                && player.getDeltaMovement().horizontalDistanceSqr() < Mth.square(player.getSpeed() * 2.5)) {
            return Kind.SWEEP;
        }
        return Kind.NORMAL;
    }

    private Clip clipFor(int slot) {
        String name = modes[slot].get();
        if (name.equals(VANILLA) || name.equals("None")) return null;
        return name.equals(CUSTOM) ? CustomSounds.clip(slot) : Synth.get(name);
    }

    /**
     * Plays the chosen sound.
     *
     * @return whether it takes the place of the game's own one
     */
    public static boolean hit(Kind kind, LivingEntity target) {
        HitSounds module = instance;
        if (module == null || !module.isEnabled()) return false;
        long now = System.currentTimeMillis();
        Struck mark = module.struck.computeIfAbsent(target, t -> new Struck());
        mark.at = now;
        Clip clip = module.clipFor(kind.ordinal());
        boolean replaces = clip != null && module.mute.get();
        // "as in Minecraft" (or a custom link that did not load) leaves this hit to the game
        mark.muteUntil = module.muteUntil = replaces ? now + LATE : 0;
        if (clip != null) clip.play(module.volume.get() / 100f, 0.97f + (float) Math.random() * 0.06f);
        return replaces;
    }

    /** Switches one kind of hit to the custom sound, after a link was applied. */
    public static void useCustom(int slot) {
        if (instance == null) return;
        int custom = instance.modes[slot].count() - 1;
        instance.modes[slot].setIndex(custom);
        instance.heard[slot] = custom;
        if (!instance.isEnabled()) instance.setEnabled(true);
    }

    public static void test(int slot) {
        Clip clip = CustomSounds.clip(slot);
        if (instance != null && clip != null) clip.play(instance.volume.get() / 100f, 1f);
    }

    /** Whether a sound of the game belongs to a hit that has already played a chosen one. */
    public static boolean mutes(SoundInstance sound) {
        HitSounds module = instance;
        if (module == null || !module.isEnabled() || !module.mute.get() || module.struck.isEmpty()) return false;
        if (!"minecraft".equals(sound.getIdentifier().getNamespace()) || sound.isRelative()) return false;
        String name = sound.getIdentifier().getPath();
        if (attack(name)) return System.currentTimeMillis() < module.muteUntil && module.mine(sound);
        if (name.endsWith(".death")) return module.clipFor(KILL) != null && module.fromTarget(sound, true);
        return hurt(name) && module.fromTarget(sound, false);
    }

    /** Sounds the game plays where the attacker stands. */
    private static boolean attack(String name) {
        return name.startsWith("entity.player.attack.") || name.startsWith("item.mace.smash") || name.equals("item.trident.hit")
                || name.startsWith("item.spear") && (name.contains("attack") || name.contains("hit"));
    }

    /** Sounds the victim makes. */
    private static boolean hurt(String name) {
        return name.startsWith("entity.") && (name.contains(".hurt") || name.endsWith(".damage")) || name.endsWith("shield.block");
    }

    /** Closer to someone else than to any place you have just been at, it is their hit. */
    private boolean mine(SoundInstance sound) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return false;
        double x = sound.getX(), y = sound.getY(), z = sound.getZ();
        double own = player.distanceToSqr(x, y, z);
        for (Vec3 at : trail) if (at != null) own = Math.min(own, at.distanceToSqr(x, y, z));
        if (own > 16) return false;
        for (var other : player.level().players()) {
            if (other != player && !FakePlayer.isDummy(other) && other.distanceToSqr(x, y, z) < own) return false;
        }
        return true;
    }

    private boolean fromTarget(SoundInstance sound, boolean death) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return false;
        double x = sound.getX(), y = sound.getY(), z = sound.getZ(), own = player.distanceToSqr(x, y, z);
        long now = System.currentTimeMillis();
        for (var e : struck.entrySet()) {
            if (death ? now - e.getValue().at > LATE && !e.getKey().isDeadOrDying() : now > e.getValue().muteUntil) continue;
            double far = e.getKey().distanceToSqr(x, y, z);
            if (far < 6 && far <= own) return true;
        }
        return false;
    }
}
