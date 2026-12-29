package dev.skypocket.sound;

import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/** Extra gain belongs to a single SkyPocket playback, never to an event ID or the UI bus. */
public interface SoundGain {
    float extraGain();

    // Minecraft clamps instance volume before mixing. Leave 0..100% unchanged and
    // add 0..10 dB above unity (roughly twice the perceived loudness at 200%).
    static float boost(float volume) {
        if (!Float.isFinite(volume) || volume <= 1f) return 1f;
        return (float) Math.pow(10, (Math.min(volume, 2f) - 1) / 2.0);
    }

    interface ChannelGain {
        void sky$setExtraGain(float gain);
    }
}

/** Same non-positional playback as SimpleSoundInstance.forUI, with a per-instance boost. */
final class BoostedUiSound extends SimpleSoundInstance implements SoundGain {
    private final float gain;

    BoostedUiSound(SoundEvent event, float pitch, float volume) {
        super(event.location(), SoundSource.UI, 1f, pitch, SoundInstance.createUnseededRandom(),
                false, 0, Attenuation.NONE, 0, 0, 0, true);
        gain = SoundGain.boost(volume);
    }

    @Override public float extraGain() { return gain; }
}
