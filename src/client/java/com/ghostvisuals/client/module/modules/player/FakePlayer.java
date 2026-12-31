package com.ghostvisuals.client.module.modules.player;

import com.ghostvisuals.client.Lang;

import com.ghostvisuals.client.module.Category;
import com.ghostvisuals.client.module.Module;
import com.mojang.authlib.GameProfile;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;

import java.util.UUID;

/**
 * A practice dummy that exists only on this computer: the server never hears about it,
 * and hits on it are counted here instead of being sent as attack packets.
 */
public class FakePlayer extends Module {
    private static final int ENTITY_ID = -73_000_001;
    private static FakePlayer instance;

    private Dummy dummy;
    private int lastHitTick;
    private float lastDamage;

    public FakePlayer() {
        super("FakePlayer", "A 20 HP practice player that only you see", Category.PLAYER);
        instance = this;
    }

    /** A dummy left in a config would have no place to stand, so the switch is not restored. */
    @Override
    public boolean isSaved() {
        return false;
    }

    public static boolean isDummy(Entity entity) {
        return entity instanceof Dummy;
    }

    @Override
    protected void onEnable() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        ClientLevel level = mc.level;
        if (player == null || level == null) return; // onTick switches it back off

        dummy = new Dummy(level, new GameProfile(UUID.randomUUID(), "FakePlayer"));
        dummy.setId(ENTITY_ID);
        dummy.snapTo(player.getX(), player.getY(), player.getZ(), player.getYRot(), player.getXRot());
        dummy.setYHeadRot(player.getYRot());
        dummy.setYBodyRot(player.getYRot());
        dummy.copyLayers(player);
        dummy.setHealth(20f);
        dummy.blocksBuilding = false;
        level.addEntity(dummy);
        lastHitTick = -100;
        lastDamage = 0f;
    }

    @Override
    protected void onDisable() {
        Dummy old = dummy;
        dummy = null;
        if (old != null && old.level() == Minecraft.getInstance().level) {
            Minecraft.getInstance().level.removeEntity(old.getId(), Entity.RemovalReason.DISCARDED);
        }
    }

    @Override
    public void onTick() {
        if (dummy == null || dummy.isRemoved() || dummy.level() != Minecraft.getInstance().level) {
            setEnabled(false);
        }
    }

    /** A left click on the dummy, with the damage worked out the way an unarmoured player would take it. */
    public static void hit(Entity target) {
        FakePlayer module = instance;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (module == null || player == null || mc.level == null || target != module.dummy) return;
        Dummy dummy = module.dummy;
        com.ghostvisuals.client.module.modules.visuals.TargetEffects.struck(dummy);

        ItemStack weapon = player.getMainHandItem();
        double[] base = {player.getAttributeBaseValue(Attributes.ATTACK_DAMAGE)};
        weapon.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            if (attribute.equals(Attributes.ATTACK_DAMAGE) && modifier.operation() == AttributeModifier.Operation.ADD_VALUE) {
                base[0] += modifier.amount();
            }
        });
        MobEffectInstance strength = player.getEffect(MobEffects.STRENGTH);
        if (strength != null) base[0] += 3 * (strength.getAmplifier() + 1);
        MobEffectInstance weakness = player.getEffect(MobEffects.WEAKNESS);
        if (weakness != null) base[0] -= 4 * (weakness.getAmplifier() + 1);

        int sharpness = 0;
        for (var entry : weapon.getEnchantments().entrySet()) {
            if (entry.getKey().is(Enchantments.SHARPNESS)) sharpness = entry.getIntValue();
        }

        float charge = player.getAttackStrengthScale(0.5f);
        boolean crit = charge > 0.9f && player.fallDistance > 0 && !player.onGround() && !player.onClimbable()
                && !player.isInWater() && !player.isSprinting() && !player.isPassenger();
        float damage = (float) Math.max(0, base[0]) * (0.2f + charge * charge * 0.8f);
        if (crit) damage *= 1.5f;
        if (sharpness > 0) damage += (0.5f * sharpness + 0.5f) * charge;
        player.resetAttackStrengthTicker();

        // Same half second of protection as a real player: only a stronger hit adds the difference.
        float dealt = damage;
        if (player.tickCount - module.lastHitTick < 10 && player.tickCount >= module.lastHitTick) {
            dealt = damage - module.lastDamage;
            if (dealt <= 0) return;
        } else {
            module.lastHitTick = player.tickCount;
        }
        module.lastDamage = damage;

        float health = Math.max(0f, dummy.getHealth() - dealt);
        dummy.setHealth(health);
        com.ghostvisuals.client.module.modules.visuals.DamageNumbers.show(dummy, dealt, crit);
        dummy.animateHurt(player.getYRot() - dummy.getYRot());
        if (crit) player.crit(dummy);
        boolean sweep = !crit && charge > 0.9f && player.onGround() && !player.isSprinting()
                && weapon.is(net.minecraft.tags.ItemTags.SWORDS);
        if (!HitSounds.hit(crit ? HitSounds.Kind.CRIT : sweep ? HitSounds.Kind.SWEEP : HitSounds.Kind.NORMAL, dummy)) {
            module.sound(dummy, crit ? SoundEvents.PLAYER_ATTACK_CRIT
                    : charge > 0.9f ? SoundEvents.PLAYER_ATTACK_STRONG : SoundEvents.PLAYER_ATTACK_WEAK);
        }

        if (health > 0f) {
            module.sound(dummy, SoundEvents.PLAYER_HURT);
            player.sendOverlayMessage(Component.literal("FakePlayer: " + hp(health) + " / 20 HP"));
        } else {
            module.sound(dummy, SoundEvents.PLAYER_DEATH);
            for (int i = 0; i < 20; i++) {
                mc.level.addParticle(ParticleTypes.POOF, dummy.getRandomX(0.6), dummy.getRandomY(), dummy.getRandomZ(0.6),
                        0, 0.02, 0);
            }
            player.sendOverlayMessage(Component.literal(Lang.t("FakePlayer is down")));
            HitSounds.killed(dummy);
            com.ghostvisuals.client.module.modules.visuals.KillEffects.died(dummy);
            module.setEnabled(false);
        }
    }

    private static String hp(float health) {
        return String.valueOf(Math.round(health * 10) / 10f).replace(".0", "");
    }

    private void sound(Entity at, SoundEvent sound) {
        Minecraft.getInstance().level.playLocalSound(at.getX(), at.getY(), at.getZ(), sound, SoundSource.PLAYERS, 1f, 1f, false);
    }

    private static final class Dummy extends RemotePlayer {
        private Dummy(ClientLevel level, GameProfile profile) {
            super(level, profile);
        }

        /** Hat, jacket and sleeve layers as the real player shows them. */
        private void copyLayers(LocalPlayer player) {
            getEntityData().set(DATA_PLAYER_MODE_CUSTOMISATION, player.getEntityData().get(DATA_PLAYER_MODE_CUSTOMISATION));
        }

        @Override
        public PlayerSkin getSkin() {
            LocalPlayer player = Minecraft.getInstance().player;
            return player != null ? player.getSkin() : super.getSkin();
        }

        // it must not shove the real player around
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
