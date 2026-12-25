package com.astravisuals.client.mixin;

import com.astravisuals.client.module.modules.visuals.Sky;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.WritableLevelData;
import org.spongepowered.asm.mixin.Mixin;

/** The place of the sun, and with it the light and the colours of the sky; the world itself keeps its time. */
@Mixin(ClientLevel.class)
public abstract class AmbienceTimeMixin extends Level {
    private AmbienceTimeMixin(WritableLevelData data, ResourceKey<Level> key, RegistryAccess access, Holder<DimensionType> type) {
        super(data, key, access, type, true, false, 0, 0);
    }

    @Override
    public float getTimeOfDay(float partialTick) {
        return dimensionType().timeOfDay(Sky.visualTicks(getLevelData().getDayTime()));
    }
}
