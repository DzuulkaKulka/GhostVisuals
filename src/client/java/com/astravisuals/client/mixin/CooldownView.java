package com.astravisuals.client.mixin;
import net.minecraft.world.item.ItemCooldowns;
import net.minecraft.resources.Identifier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import java.util.Map;
@Mixin(ItemCooldowns.class)
public interface CooldownView {
    @Accessor("tickCount") int astra$tick();
    @Accessor("cooldowns") Map<Identifier,Object> astra$entries();
}
