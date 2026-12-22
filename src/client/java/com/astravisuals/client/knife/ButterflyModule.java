package com.astravisuals.client.knife;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.item.ItemStack;

/**
 * The switch for a client module. While it is on, every sword of the local player looks and moves like the butterfly knife.
 * It only changes what is drawn: the item, its damage and everything sent to the server stay those of the sword.
 */
public final class ButterflyModule {
	private static boolean enabled;

	private ButterflyModule() {
	}

	public static boolean isEnabled() {
		return enabled;
	}

	public static void setEnabled(boolean value) {
		enabled = value;
	}

	/** Bind this to the key that should play the inspect animation. */
	public static void inspect() {
		if (holding()) {
			KnifeAnimator.inspect();
		}
	}

	/** Bind this to the key that should close and open the knife. */
	public static void toggleClosed() {
		if (holding()) {
			KnifeAnimator.toggle();
		}
	}

	private static boolean holding() {
		Minecraft client = Minecraft.getInstance();
		return client.player != null && looksLikeKnife(client.player.getMainHandItem());
	}

	/** True for any sword while the module is on. */
	public static boolean looksLikeKnife(ItemStack stack) {
		return replaces(stack);
	}

	static boolean replaces(ItemStack stack) {
		return enabled && stack.is(ItemTags.SWORDS);
	}

	/** The stack to take the model from in the inventory and in third person. Other players keep their real swords. */
	public static ItemStack modelStack(ItemStack stack, ItemOwner owner) {
		if (owner == null || !replaces(stack) || owner.asLivingEntity() != Minecraft.getInstance().player) {
			return stack;
		}
		ItemStack knife = stack.copy();
		knife.set(DataComponents.ITEM_MODEL, Knife.id("butterfly_knife"));
		return knife;
	}
}
