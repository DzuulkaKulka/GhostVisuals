package com.astravisuals.client.hud;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.EquipmentSlot;

import java.util.Arrays;

/** One notification per armor piece when it drops under the limit; it re-arms once the piece is repaired or swapped. */
final class ArmorWatch {

    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final String[] NAMES = {"Helmet", "Chestplate", "Leggings", "Boots"};

    private final boolean[] low = new boolean[SLOTS.length];

    void check(Minecraft mc, float limit) {
        var player = mc.player;
        if (player == null || limit <= 0f) {
            Arrays.fill(low, false);
            return;
        }
        for (int i = 0; i < SLOTS.length; i++) {
            var stack = player.getItemBySlot(SLOTS[i]);
            boolean damageable = !stack.isEmpty() && stack.isDamageableItem() && stack.getMaxDamage() > 0;
            float left = damageable ? 1f - (float) stack.getDamageValue() / stack.getMaxDamage() : 1f;
            if (damageable && left < limit) {
                if (!low[i]) Notifications.durability(NAMES[i], left);
                low[i] = true;
            } else if (!damageable || left >= limit + 0.02f) {
                // a small margin, so a piece hovering at the limit does not notify twice
                low[i] = false;
            }
        }
    }
}
