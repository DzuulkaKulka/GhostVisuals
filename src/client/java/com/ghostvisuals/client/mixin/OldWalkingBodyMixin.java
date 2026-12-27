package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.module.modules.player.OldWalking;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Walking sideways turns the body towards the way you go. Here it follows the look instead. */
@Mixin(LivingEntity.class)
public class OldWalkingBodyMixin {
    @Shadow public float yBodyRot;

    @ModifyVariable(method = "tickHeadTurn", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private float ghostvisuals$straight(float turn) {
        LivingEntity self = (LivingEntity) (Object) this;
        // Standing asks for the turn it already has, and that stays as in the plain game.
        return turn != yBodyRot && self.level().isClientSide() && OldWalking.straight(self) ? self.getYRot() : turn;
    }
}
