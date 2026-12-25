package com.astravisuals.client.mixin;

import com.astravisuals.client.module.modules.visuals.Sky;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.world.timeline.AttributeTrackSampler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.function.LongSupplier;

@Mixin(AttributeTrackSampler.class)
public abstract class AmbienceTimeMixin {
    @WrapOperation(method = "applyTimeBased", at = @At(value = "INVOKE",
            target = "Ljava/util/function/LongSupplier;getAsLong()J", remap = false))
    private long astravisuals$time(LongSupplier clock, Operation<Long> original) {
        long ticks = original.call(clock);
        // the server of a local world samples the same tracks on its own thread
        return RenderSystem.isOnRenderThread() ? Sky.visualTicks(ticks) : ticks;
    }
}
