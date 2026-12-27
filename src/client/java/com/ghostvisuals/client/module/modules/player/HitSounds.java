package com.ghostvisuals.client.module.modules.player;

import com.ghostvisuals.client.gui.HitSoundsScreen;
import com.ghostvisuals.client.module.Category;
import com.ghostvisuals.client.module.Module;
import com.ghostvisuals.client.module.setting.ActionSetting;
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

import java.util.Set;

/** Replaces the sound of your own hits, separately for normal, critical and sweeping ones. */
public class HitSounds extends Module {

    public enum Kind { NORMAL, CRIT, SWEEP }

    private static final String VANILLA = "Vanilla", CUSTOM = "Custom";
    private static final String[] OPTIONS = {VANILLA, "Bell", "Bubble", "Pop", "Click", "Coin", "Wood", CUSTOM};
    private static final Set<String> REPLACED = Set.of("entity.player.attack.crit", "entity.player.attack.sweep",
            "entity.player.attack.strong", "entity.player.attack.weak", "entity.player.attack.knockback",
            "entity.player.attack.nodamage");

    private static HitSounds instance;

    private final ModeSetting[] modes = {
            new ModeSetting("Normal hit", OPTIONS, 3),
            new ModeSetting("Crit", OPTIONS, 1),
            new ModeSetting("Sweep", OPTIONS, 2)};
    private final NumberSetting volume = new NumberSetting("Volume", 100, 10, 200, 5, "%").asPercent(100f);
    private final int[] heard = {-1, -1, -1};
    private long muteUntil;

    public HitSounds() {
        super("HitSounds", "Your own sounds for hits, crits and sweeps", Category.PLAYER);
        instance = this;
        for (ModeSetting mode : modes) add(mode);
        add(volume);
        add(new ActionSetting("Custom sounds", "Open", () -> {
            Minecraft mc = Minecraft.getInstance();
            mc.gui.setScreen(new HitSoundsScreen(mc.gui.screen()));
        }));
        AttackEntityCallback.EVENT.register((player, level, hand, entity, hit) -> {
            if (level.isClientSide() && player == Minecraft.getInstance().player && entity instanceof LivingEntity
                    && !FakePlayer.isDummy(entity)) {
                hit(kindOf(Minecraft.getInstance().player));
            }
            return InteractionResult.PASS;
        });
    }

    @Override
    protected void onEnable() {
        CustomSounds.ensureLoaded();
        for (int i = 0; i < modes.length; i++) heard[i] = modes[i].getIndex();
    }

    /** Picking a sound in the menu plays it once. */
    @Override
    public void onTick() {
        for (int i = 0; i < modes.length; i++) {
            if (heard[i] == modes[i].getIndex()) continue;
            heard[i] = modes[i].getIndex();
            Clip clip = clipFor(i);
            if (clip != null) clip.play(volume.get() / 100f, 1f);
        }
    }

    private static Kind kindOf(LocalPlayer player) {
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
        if (name.equals(VANILLA)) return null;
        return name.equals(CUSTOM) ? CustomSounds.clip(slot) : Synth.get(name);
    }

    /** Plays the chosen sound; with Vanilla (or a custom link that did not load) the game's own stays. */
    public static boolean hit(Kind kind) {
        HitSounds module = instance;
        if (module == null || !module.isEnabled()) return false;
        Clip clip = module.clipFor(kind.ordinal());
        if (clip == null) return false;
        module.muteUntil = System.currentTimeMillis() + 700;
        clip.play(module.volume.get() / 100f, 0.97f + (float) Math.random() * 0.06f);
        return true;
    }

    /** Switches one kind of hit to the custom sound, after a link was applied. */
    public static void useCustom(int slot) {
        if (instance == null) return;
        instance.modes[slot].setIndex(OPTIONS.length - 1);
        instance.heard[slot] = OPTIONS.length - 1;
        if (!instance.isEnabled()) instance.setEnabled(true);
    }

    public static void test(int slot) {
        Clip clip = CustomSounds.clip(slot);
        if (instance != null && clip != null) clip.play(instance.volume.get() / 100f, 1f);
    }

    /** Whether the game's attack sound belongs to a hit we have just replaced. */
    public static boolean mutes(SoundInstance sound) {
        HitSounds module = instance;
        if (module == null || !module.isEnabled() || System.currentTimeMillis() > module.muteUntil) return false;
        if (!"minecraft".equals(sound.getIdentifier().getNamespace()) || !REPLACED.contains(sound.getIdentifier().getPath())) {
            return false;
        }
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) return false;
        double own = player.distanceToSqr(sound.getX(), sound.getY(), sound.getZ());
        if (own >= 36) return false;
        // the sound plays where the attacker stands, so closer to someone else it is their hit
        for (var other : player.level().players()) {
            if (other != player && !FakePlayer.isDummy(other)
                    && other.distanceToSqr(sound.getX(), sound.getY(), sound.getZ()) < own) return false;
        }
        return true;
    }
}
