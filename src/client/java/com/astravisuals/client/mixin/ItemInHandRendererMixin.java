package com.astravisuals.client.mixin;

import com.astravisuals.client.module.modules.visuals.Swing;
import com.astravisuals.client.module.modules.visuals.ViewModel;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.world.entity.HumanoidArm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
    @Inject(method = "applyItemArmTransform", at = @At("HEAD"))
    private void astravisuals$move(PoseStack pose, HumanoidArm arm, float equip, CallbackInfo ci) {
        ViewModel.translate(pose, arm);
    }

    @Inject(method = "applyItemArmTransform", at = @At("RETURN"))
    private void astravisuals$turn(PoseStack pose, HumanoidArm arm, float equip, CallbackInfo ci) {
        ViewModel.rotate(pose, arm);
    }

    @Inject(method = "renderPlayerArm", at = @At("HEAD"))
    private void astravisuals$bareHand(PoseStack pose, SubmitNodeCollector collector, int light, float equip,
                                       float attack, HumanoidArm arm, CallbackInfo ci) {
        ViewModel.translate(pose, arm);
        ViewModel.rotate(pose, arm);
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
    private float ghost$vertical(float attack, @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) PoseStack pose,
                                 @com.llamalad7.mixinextras.sugar.Local(argsOnly = true) net.minecraft.world.InteractionHand hand) {
        Swing.keyframe(pose, attack, hand);
        return Swing.verticalOnly(attack, pose, hand);
    }

    @Inject(method = "swingArm", at = @At("HEAD"), cancellable = true)
    private void astravisuals$swing(float attack, PoseStack pose, int dir, HumanoidArm arm, CallbackInfo ci) {
        if (Swing.apply(pose, attack, dir, arm)) ci.cancel();
    }
}
