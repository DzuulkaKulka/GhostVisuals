package com.astravisuals.client.mixin;

import com.astravisuals.client.module.modules.visuals.TotemCustomizer;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(SoundEngine.class)
public class TotemVolumeMixin {
    @ModifyReturnValue(method = "calculateVolume(Lnet/minecraft/client/resources/sounds/SoundInstance;)F", at = @At("RETURN"))
    private float ghostvisuals$totem(float volume, SoundInstance sound) {
        return TotemCustomizer.volume(sound, volume);
    }
}
