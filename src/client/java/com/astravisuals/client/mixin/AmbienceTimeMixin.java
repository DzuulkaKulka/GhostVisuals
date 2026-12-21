package com.astravisuals.client.mixin;

import com.astravisuals.client.module.modules.visuals.Sky;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.ClientClockManager;
import net.minecraft.core.Holder;
import net.minecraft.world.clock.ClockManager;
import net.minecraft.world.clock.WorldClock;
import net.minecraft.world.clock.WorldClocks;
import net.minecraft.world.timeline.AttributeTrackSampler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(AttributeTrackSampler.class)
public abstract class AmbienceTimeMixin {
    @WrapOperation(method = "applyTimeBased", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/clock/ClockManager;getTotalTicks(Lnet/minecraft/core/Holder;)J"))
    private long astravisuals$time(ClockManager manager, Holder<WorldClock> clock, Operation<Long> original) {
        long ticks = original.call(manager, clock);
        return manager instanceof ClientClockManager && clock.is(WorldClocks.OVERWORLD)
                ? Sky.visualTicks(ticks) : ticks;
    }
}
