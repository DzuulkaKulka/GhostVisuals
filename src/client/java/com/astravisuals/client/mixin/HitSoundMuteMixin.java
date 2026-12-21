package com.astravisuals.client.mixin;

import com.astravisuals.client.module.modules.player.HitSounds;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEngine;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Silences the game's own attack sound for a hit that already played a chosen one. */
@Mixin(SoundEngine.class)
public class HitSoundMuteMixin {
    @Inject(method = "play", at = @At("HEAD"), cancellable = true)
    private void ghostvisuals$mute(SoundInstance sound, CallbackInfoReturnable<SoundEngine.PlayResult> cir) {
        if (HitSounds.mutes(sound)) cir.setReturnValue(SoundEngine.PlayResult.NOT_STARTED);
    }
}
