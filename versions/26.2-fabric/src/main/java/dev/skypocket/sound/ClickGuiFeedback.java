package dev.skypocket.sound;

import dev.skypocket.config.ClickGuiSoundConfig;

import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;

/** One automatic UI sound, independent of previews and real alerts. Client thread only. */
final class ClickGuiFeedback {
    interface Track extends SoundPreview.Track { long startedAt(); }
    interface Player { Track play(String id, float volume, float pitch, PlaybackPurpose purpose); }

    private final LongSupplier clock;
    private final BooleanSupplier blocked;
    private final Player player;
    private Track current;
    private PlaybackPurpose purpose;
    private Object owner;
    private String id, failed;
    private long requested, failedAt, lastSlider;
    private boolean hasSlider;

    ClickGuiFeedback(LongSupplier clock, BooleanSupplier blocked, Player player) {
        this.clock = clock;
        this.blocked = blocked;
        this.player = player;
    }

    void open(Object token, ClickGuiSoundConfig cfg) {
        play(token, cfg, PlaybackPurpose.OPEN);
    }

    void click(Object token, ClickGuiSoundConfig cfg) {
        play(token, cfg, PlaybackPurpose.CLICK);
    }

    boolean slider(Object token, ClickGuiSoundConfig cfg) {
        return play(token, cfg, PlaybackPurpose.SLIDER);
    }

    private boolean play(Object token, ClickGuiSoundConfig cfg, PlaybackPurpose next) {
        tick(cfg);
        var cue = next.cue(cfg);
        if (!allowed(cfg, cue)) return false;
        long now = clock.getAsLong();
        if (cue.sound.equals(failed) && now - failedAt < TimeUnit.SECONDS.toNanos(5)) return false;
        if (next == PlaybackPurpose.SLIDER && hasSlider
                && now - lastSlider < TimeUnit.MILLISECONDS.toNanos(50)) return false;
        stop();
        purpose = next;
        owner = token;
        id = cue.sound;
        requested = now;
        // Bound submission work even when the engine is busy. A rejected request
        // does not consume the widget's distance threshold.
        if (next == PlaybackPurpose.SLIDER) {
            lastSlider = now;
            hasSlider = true;
        }
        current = player.play(id, cfg.volume, cue.pitch, next);
        tick(cfg);
        return current != null;
    }

    private boolean allowed(ClickGuiSoundConfig cfg, ClickGuiSoundConfig.Cue cue) {
        return cfg.enabled && cue.enabled && cfg.volume > 0 && !blocked.getAsBoolean();
    }

    void tick(ClickGuiSoundConfig cfg) {
        if (current == null) return;
        long now = clock.getAsLong();
        var cue = purpose.cue(cfg);
        if (!allowed(cfg, cue) || !id.equals(cue.sound)) {
            stop();
        } else if ("PENDING".equals(current.state())) {
            if (purpose.expired(now - requested)) stop();
        } else if (!current.isActive()) {
            if (current.state().startsWith("FAILED")) {
                failed = id;
                failedAt = now;
            }
            stop();
        } else {
            // A decoded stream can start almost one full interval after submission.
            if (purpose == PlaybackPurpose.SLIDER) lastSlider = current.startedAt();
            if (purpose.finished(now - current.startedAt())) stop();
        }
    }

    void stop(Object token) {
        if (token == owner) stop();
    }

    void stop() {
        if (current != null) current.stop();
        current = null;
        owner = null;
        id = null;
    }

    void retry() { failed = null; }
}
