package dev.skypocket.sound;

import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundSource;

import java.util.concurrent.CompletableFuture;

/** Fabric's stream hook is only invoked for sounds.json entries with stream=true. */
final class CustomSoundInstance extends AbstractSoundInstance implements SoundGain {
    private final float gain;

    @Override public float extraGain() { return gain; }

    private final PcmAudioStream audio;
    private volatile boolean requested;

    CustomSoundInstance(PcmAudioStream audio, float volume, float pitch) {
        super(Identifier.fromNamespaceAndPath("skypocket", "custom_stream"),
                SoundSource.UI, SoundInstance.createUnseededRandom());
        this.audio = audio;
        this.volume = Math.min(volume, 1f);
        gain = SoundGain.boost(volume);
        this.pitch = pitch;
        relative = true;
        attenuation = Attenuation.NONE;
    }

    @Override
    public CompletableFuture<AudioStream> getAudioStream(SoundBufferLibrary library,
                                                           Identifier path, boolean looping) {
        requested = true;
        return CompletableFuture.completedFuture(audio);
    }

    String status(boolean active, boolean rejected) {
        return audio.status(active, rejected) + " / Fabric=" + requested;
    }

    void discard() {
        audio.close();
    }
}
