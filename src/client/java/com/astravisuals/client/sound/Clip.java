package com.astravisuals.client.sound;

import net.fabricmc.fabric.api.client.sound.v1.FabricSoundInstance;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.BufferUtils;

import javax.sound.sampled.AudioFormat;
import java.nio.ByteBuffer;
import java.util.concurrent.CompletableFuture;

/** A decoded sound held in memory and played through the game's own sound engine. */
public record Clip(ByteBuffer data, AudioFormat format) {

    /** Heard "in your head", like a button click. */
    public void play(float volume, float pitch) {
        Playing sound = new Playing(this, volume, pitch);
        sound.inHead();
        Minecraft.getInstance().getSoundManager().play(sound);
    }

    public void playAt(Vec3 at, float volume, float pitch) {
        Playing sound = new Playing(this, volume, pitch);
        sound.at(at);
        Minecraft.getInstance().getSoundManager().play(sound);
    }

    private static final class Playing extends AbstractSoundInstance implements FabricSoundInstance {
        private final Clip clip;

        private Playing(Clip clip, float volume, float pitch) {
            super(Identifier.fromNamespaceAndPath("astravisuals", "hit"), SoundSource.PLAYERS, SoundInstance.createUnseededRandom());
            this.clip = clip;
            this.volume = volume;
            this.pitch = pitch;
        }

        private void inHead() {
            relative = true;
            attenuation = SoundInstance.Attenuation.NONE;
        }

        private void at(Vec3 position) {
            x = position.x;
            y = position.y;
            z = position.z;
        }

        @Override
        public CompletableFuture<AudioStream> getAudioStream(SoundBufferLibrary loader, Identifier id, boolean loop) {
            return CompletableFuture.completedFuture(new Stream(clip));
        }
    }

    private static final class Stream implements AudioStream {
        private final ByteBuffer left;
        private final AudioFormat format;

        private Stream(Clip clip) {
            left = clip.data.duplicate();
            format = clip.format;
        }

        @Override
        public AudioFormat getFormat() {
            return format;
        }

        @Override
        public ByteBuffer read(int size) {
            int n = Math.min(size, left.remaining());
            ByteBuffer out = BufferUtils.createByteBuffer(n);
            ByteBuffer part = left.duplicate();
            part.limit(part.position() + n);
            out.put(part).flip();
            left.position(left.position() + n);
            return out;
        }

        @Override
        public void close() {
        }
    }
}
