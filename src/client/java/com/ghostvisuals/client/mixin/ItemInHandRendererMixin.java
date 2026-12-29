package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.module.modules.visuals.Swing;
import com.ghostvisuals.client.module.modules.visuals.ViewModel;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
    // Both draw calls: the crossbow and everything else. The swing and the use pose are already in the pose.
    @Inject(method = "submitArmWithItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;I)V"))
    private void ghostvisuals$turn(AbstractClientPlayer player, float partialTick, float xRot, InteractionHand hand, float attack, ItemStack stack,
                                   float equip, PoseStack pose, SubmitNodeCollector collector, int light, CallbackInfo ci) {
        ViewModel.turn(pose, ghost$arm(player, hand));
    }

    // Before the second translate: vanilla has placed and swung the hand, the arm itself comes next.
    @Inject(method = "renderPlayerArm", at = @At(value = "INVOKE",
            target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V", ordinal = 1))
    private void ghostvisuals$bareHand(PoseStack pose, SubmitNodeCollector collector, int light, float equip,
                                       float attack, HumanoidArm arm, CallbackInfo ci) {
        ViewModel.turnBareHand(pose, arm);
    }

    @Unique
    private static HumanoidArm ghost$arm(AbstractClientPlayer player, InteractionHand hand) {
        return hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
    }

    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method = "tick", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;getItemSwapScale(F)F"))
    private float ghost$steadyGrip(float vanilla) {
        return Swing.custom() ? 1f : vanilla;
    }

    // After pushPose, before any hand-local rotation. Slot 5 is attack progress.
    @org.spongepowered.asm.mixin.injection.ModifyVariable(method = "submitArmWithItem", argsOnly = true, index = 5,
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;pushPose()V",
                    ordinal = 0, shift = At.Shift.AFTER))
    private float ghost$placeAndSwing(float attack, @Local(argsOnly = true) PoseStack pose, @Local(argsOnly = true) InteractionHand hand,
                                      @Local(argsOnly = true) ItemStack stack, @Local(argsOnly = true) AbstractClientPlayer player) {
        ViewModel.place(pose, ghost$arm(player, hand), stack, hand, player.getOffhandItem().isEmpty());
        Swing.keyframe(pose, attack, hand);
        return Swing.vanillaAttack(attack, hand);
    }

    @Inject(method = "swingArm", at = @At("HEAD"), cancellable = true)
    private void ghostvisuals$swing(float attack, PoseStack pose, int dir, HumanoidArm arm, CallbackInfo ci) {
        if (Swing.replaces(arm)) ci.cancel();
    }
}
