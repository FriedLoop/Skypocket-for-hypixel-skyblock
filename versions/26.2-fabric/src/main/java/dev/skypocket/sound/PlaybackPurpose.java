package dev.skypocket.sound;

import dev.skypocket.config.ClickGuiSoundConfig;
import java.util.concurrent.TimeUnit;

/** Ordered by increasing priority. The deadline applies only to preparation. */
enum PlaybackPurpose {
    SLIDER(50, 150), CLICK(100, 350), OPEN(200, 1500), PREVIEW(3000, 0), ALERT(500, 0);

    boolean automatic() { return duration > 0; }

    ClickGuiSoundConfig.Cue cue(ClickGuiSoundConfig cfg) {
        return switch (this) {
            case SLIDER -> cfg.slider;
            case CLICK -> cfg.click;
            case OPEN -> cfg.open;
            default -> throw new IllegalStateException("Not a GUI cue");
        };
    }

    private final long deadline;

    private final long duration;

    boolean finished(long elapsedNanos) { return automatic() && elapsedNanos >= duration; }

    PlaybackPurpose(long millis, long durationMillis) {
        duration = TimeUnit.MILLISECONDS.toNanos(durationMillis);
        deadline = TimeUnit.MILLISECONDS.toNanos(millis);
    }

    boolean expired(long elapsedNanos) { return elapsedNanos >= deadline; }
}
