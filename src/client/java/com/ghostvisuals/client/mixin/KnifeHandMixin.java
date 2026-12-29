package com.ghostvisuals.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.ghostvisuals.client.knife.FirstPersonKnife;
import com.ghostvisuals.client.module.modules.visuals.ViewModel;

@Mixin(ItemInHandRenderer.class)
abstract class KnifeHandMixin {
	@Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
	private void butterfly$submitKnife(AbstractClientPlayer player, float partialTick, float xRot, InteractionHand hand, float attack, ItemStack stack,
		float inverseArmHeight, PoseStack poseStack, SubmitNodeCollector collector, int light, CallbackInfo ci) {
		// all are asked every time: one that is off has to notice that its knife is gone
		poseStack.pushPose();
		ViewModel.whole(poseStack, hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite());
		boolean drawn = FirstPersonKnife.submit(player, partialTick, hand, stack, inverseArmHeight, poseStack, collector, light)
			| com.ghostvisuals.client.karambit.FirstPersonKnife.submit(player, partialTick, hand, stack, inverseArmHeight, poseStack, collector, light)
			| com.ghostvisuals.client.m9.FirstPersonKnife.submit(player, partialTick, hand, stack, inverseArmHeight, poseStack, collector, light);
		poseStack.popPose();
		if (drawn) ci.cancel();
	}
}
