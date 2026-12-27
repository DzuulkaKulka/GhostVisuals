package com.ghostvisuals.client.mixin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(targets="net.minecraft.world.item.ItemCooldowns$CooldownInstance")
public interface CooldownEnd {
    @Accessor("endTime") int ghostvisuals$end();
}
