package dev.skypocket.config;

import dev.skypocket.util.FileName;

import java.util.Locale;
import java.util.regex.Pattern;

/** Per-alert settings. The owning module decides when an alert should fire. */
public final class AlertSoundConfig {
    private static final Pattern EVENT = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");

    public String sound;
    public float volume = Float.NaN;
    public float pitch = Float.NaN;

    // Missing fields must use the owning alert's defaults, including when Gson reads a partial object.
    private AlertSoundConfig() {}

    public AlertSoundConfig(String sound, float volume, float pitch) {
        this.sound = sound;
        this.volume = volume;
        this.pitch = pitch;
    }

    public static AlertSoundConfig repair(AlertSoundConfig audio, String sound, float volume, float pitch) {
        if (audio == null) return new AlertSoundConfig(sound, volume, pitch);
        audio.sanitize(sound, volume, pitch);
        return audio;
    }

    public void sanitize(String defaultSound, float defaultVolume, float defaultPitch) {
        if (!validSound(sound)) sound = defaultSound;
        volume = Float.isFinite(volume) ? Math.clamp(volume, 0f, 2f) : defaultVolume;
        pitch = Float.isFinite(pitch) ? Math.clamp(pitch, .5f, 2f) : defaultPitch;
    }

    public static boolean validSound(String id) {
        return id != null && (EVENT.matcher(id).matches() && !id.equals("skypocket:custom_stream")
                || FileName.usable(id) && id.length() > 4 && id.toLowerCase(Locale.ROOT).endsWith(".mp3"));
    }
}
