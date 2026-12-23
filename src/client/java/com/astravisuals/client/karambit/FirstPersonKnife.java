package com.astravisuals.client.karambit;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;

public final class FirstPersonKnife {
	private static int slot = -1;

	private FirstPersonKnife() {
	}

	/** @return true when the knife was drawn here and the vanilla hand code must be skipped */
	public static boolean submit(AbstractClientPlayer player, float partialTick, InteractionHand hand, ItemStack stack, float inverseArmHeight,
		PoseStack poseStack, SubmitNodeCollector collector, int light) {
		boolean mainHand = hand == InteractionHand.MAIN_HAND;
		if (!SzponModule.looksLikeKnife(stack)) {
			if (mainHand) {
				KnifeAnimator.hidden();
			}
			return false;
		}
		if (player.isScoping()) {
			return true;
		}
		if (mainHand && slot != player.getInventory().getSelectedSlot()) {   // from one sword straight to another: draw it again
			slot = player.getInventory().getSelectedSlot();
			KnifeAnimator.hidden();
		}
		boolean left = (mainHand ? player.getMainArm() : player.getMainArm().getOpposite()) == HumanoidArm.LEFT;
		// the vanilla lowering is only wanted while the knife is being put away: taking it out is the draw animation
		boolean leaving = !mainHand || !SzponModule.looksLikeKnife(player.getMainHandItem());
		float[] pose = mainHand ? KnifeAnimator.frame(partialTick) : KnifeAnimator.rest();
		// the second arm is shown when that hand is free; an item in it is drawn by the game
		boolean otherHand = mainHand && player.getOffhandItem().isEmpty();
		KnifeRenderer.submit(player, poseStack, collector, pose, left, otherHand, leaving ? inverseArmHeight : 0.0F, light, stack.hasFoil());
		return true;
	}
}
