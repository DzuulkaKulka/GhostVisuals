package com.astravisuals.client.karambit;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;

/**
 * One sound per animation, named like the animation in sounds.json. Attacks have none: only the sounds of the game are heard then. Every clack inside it is timed to the animation, so the sound
 * starts together with it, keeps its pitch and stops when another animation takes over. Only the local player hears it.
 */
final class KnifeSounds {
	private static SoundInstance playing;
	static float volume = 1.0F;
	static String last = "";

	private KnifeSounds() {
	}

	static void play(String animation) {
		stop();
		last = animation;
		if (volume <= 0 || animation.equals("idle") || animation.startsWith("attack_")) {
			return;
		}
		playing = new SimpleSoundInstance(Karambit.id(animation), SoundSource.PLAYERS, volume, 1.0F, SoundInstance.createUnseededRandom(),
			false, 0, SoundInstance.Attenuation.NONE, 0, 0, 0, true);
		Minecraft.getInstance().getSoundManager().play(playing);
	}

	static void stop() {
		if (playing != null) {
			Minecraft.getInstance().getSoundManager().stop(playing);
			playing = null;
		}
	}
}
