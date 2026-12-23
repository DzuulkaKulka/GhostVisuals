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
	private static KnifeStyle style = KnifeStyle.DEFAULT;

	private ButterflyModule() {
	}

	public static boolean isEnabled() {
		return enabled;
	}

	public static void setEnabled(boolean value) {
		enabled = value;
	}

	public static KnifeStyle style() {
		return style;
	}

	/** Changes the look at once, in the hand and in the inventory. */
	public static void setStyle(KnifeStyle value) {
		style = value;
	}

	/** Bind this to the key that should play the inspect animation. */
	public static void inspect() {
		if (holding()) {
			KnifeAnimator.inspect();
		}
	}

	/**
	 * Bind this to the key that should cancel the animation: the knife goes back to rest from wherever it is. A hit that was already made stays.
	 * @return false when nothing was playing
	 */
	public static boolean cancel() {
		return holding() && KnifeAnimator.cancel();
	}

	/** Bind this to the key that should close and open the knife. */
	public static void toggleClosed() {
		if (holding()) {
			KnifeAnimator.toggle();
		}
	}

	/** 0 is silent, 1 is normal. The players volume in the game's sound options applies on top of it. */
	public static void setSoundVolume(float volume) {
		KnifeSounds.volume = Math.clamp(volume, 0.0F, 1.0F);
	}

	private static boolean holding() {
		Minecraft client = Minecraft.getInstance();
		return client.player != null && client.options.getCameraType().isFirstPerson() && looksLikeKnife(client.player.getMainHandItem());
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
