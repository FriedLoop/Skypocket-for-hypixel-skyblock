package dev.skypocket.sound;

import dev.skypocket.SkyPocketLog;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundSource;

import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;

/** One client-thread GUI preview. Each widget owns a token independent of page and setting identity. */
public final class SoundPreview {
    public static final SoundPreview INSTANCE = new SoundPreview(System::nanoTime, SoundPreview::gameMuted, SoundManager::playTracked);

    static boolean gameMuted() {
        var options = Minecraft.getInstance().options;
        return options.getSoundSourceVolume(SoundSource.MASTER) <= 0
                || options.getSoundSourceVolume(SoundSource.UI) <= 0;
    }

    public enum State { IDLE, PENDING, LOADING, PLAYING, MUTED, BUSY, UNAVAILABLE, NOT_STARTED, EXPIRED, FAILED }
    interface Track {
        boolean isActive();
        String state();
        void stop();
    }
    interface Player { Track play(String id, float gain, float pitch); }

    private final LongSupplier clock;
    private final BooleanSupplier muted;
    private final Player player;
    private Object owner;
    private String id;
    private Track track;
    private long since;
    private State state = State.IDLE;

    SoundPreview(LongSupplier clock, BooleanSupplier muted, Player player) {
        this.clock = clock;
        this.muted = muted;
        this.player = player;
    }

    public State state(Object token, String sound) {
        return owner == token && id != null && id.equals(sound) ? state : State.IDLE;
    }

    boolean active() { return track != null; }

    public void toggle(Object token, String sound, float gain, float pitch) {
        boolean stop = track != null && owner == token && sound.equals(id);
        clear();
        if (stop) return;
        owner = token;
        id = sound;
        since = clock.getAsLong();
        if (gain <= 0 || muted.getAsBoolean()) {
            state = State.MUTED;
            return;
        }
        try {
            track = player.play(sound, gain, pitch);
        } catch (RuntimeException failure) {
            SkyPocketLog.of("sound").warn("Preview failed for " + sound, failure);
            state = State.FAILED;
            return;
        }
        tick();
    }

    public void stop(Object token) {
        if (owner == token) clear();
    }

    void clear() {
        if (track != null) track.stop();
        track = null;
        owner = null;
        id = null;
        state = State.IDLE;
    }

    void tick() {
        if (owner == null) return;
        long now = clock.getAsLong();
        if (track == null) {
            if (now - since >= 2_000_000_000L) clear();
        } else if ("PENDING".equals(track.state())) {
            if (PlaybackPurpose.PREVIEW.expired(now - since)) {
                track.stop();
                track = null;
                state = State.EXPIRED;
                since = now;
            } else {
                state = now - since >= 150_000_000L ? State.LOADING : State.PENDING;
            }
        } else if (track.isActive()) {
            // Only preparation has a deadline. Let the engine report natural completion.
            state = State.PLAYING;
        } else {
            state = switch (track.state()) {
                case "BUSY" -> State.BUSY;
                case "MUTED" -> State.MUTED;
                case "INVALID", "UNAVAILABLE" -> State.UNAVAILABLE;
                case "NOT_STARTED" -> State.NOT_STARTED;
                case "EXPIRED" -> State.EXPIRED;
                default -> track.state().startsWith("FAILED") ? State.FAILED : State.IDLE;
            };
            track = null;
            since = now;
            if (state == State.IDLE) clear();
        }
    }
}
