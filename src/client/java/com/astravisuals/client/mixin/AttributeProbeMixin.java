package com.astravisuals.client.mixin;


import com.astravisuals.client.module.modules.visuals.Sky;
import net.minecraft.world.attribute.EnvironmentAttribute;
import net.minecraft.world.attribute.EnvironmentAttributeProbe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EnvironmentAttributeProbe.class)
public abstract class AttributeProbeMixin {


    @SuppressWarnings("unchecked")
    @Inject(method = "getValue", at = @At("RETURN"), cancellable = true)
    private <V> void astravisuals$sky(EnvironmentAttribute<V> attribute, float partialTicks, CallbackInfoReturnable<V> cir) {
        Object override = Sky.attributeOverride(attribute, cir.getReturnValue());

        if (override != null) cir.setReturnValue((V) override);
    }
}
