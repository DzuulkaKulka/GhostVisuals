package com.ghostvisuals.client.mixin;

import com.ghostvisuals.client.module.modules.visuals.Sky;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Ambience weather. Level is shared with the integrated server, so only ClientLevel is touched. */
@Mixin(Level.class)
public abstract class WeatherMixin {
    @Inject(method = "getRainLevel", at = @At("RETURN"), cancellable = true)
    private void ghostvisuals$rain(float partial, CallbackInfoReturnable<Float> cir) {
        if ((Object) this instanceof ClientLevel) cir.setReturnValue(Sky.rainLevel(cir.getReturnValueF()));
    }

    @Inject(method = "getThunderLevel", at = @At("RETURN"), cancellable = true)
    private void ghostvisuals$thunder(float partial, CallbackInfoReturnable<Float> cir) {
        if ((Object) this instanceof ClientLevel) cir.setReturnValue(Sky.thunderLevel(cir.getReturnValueF()));
    }
}
