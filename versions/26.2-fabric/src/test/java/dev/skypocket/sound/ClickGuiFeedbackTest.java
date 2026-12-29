package dev.skypocket.sound;

import dev.skypocket.config.ClickGuiSoundConfig;
import dev.skypocket.config.ModConfig;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;

class ClickGuiFeedbackTest {
    private static final class Track implements ClickGuiFeedback.Track {
        String state = "PENDING";
        long start;
        boolean stopped;
        public String state() { return state; }
        public long startedAt() { return start; }
        public void stop() { stopped = true; }
        public boolean isActive() { return !stopped && !state.startsWith("FAILED"); }
    }

    private long now;
    private boolean blocked;
    private final Object owner = new Object();
    private final ClickGuiSoundConfig cfg = new ClickGuiSoundConfig();
    private final ArrayList<Track> tracks = new ArrayList<>();
    private final ClickGuiFeedback feedback = new ClickGuiFeedback(() -> now, () -> blocked, (id, volume, pitch, purpose) -> {
        assertEquals(purpose.cue(cfg).sound, id);
        assertEquals(cfg.volume, volume);
        assertEquals(purpose.cue(cfg).pitch, pitch);
        var track = new Track();
        tracks.add(track);
        return track;
    });

    @Test void disabledSilentAndPreviewBlockedRequestsNeverReachPlayer() {
        cfg.enabled = false;
        feedback.open(owner, cfg);
        cfg.enabled = true;
        cfg.open.enabled = false;
        feedback.open(owner, cfg);
        cfg.open.enabled = true;
        cfg.volume = 0;
        feedback.open(owner, cfg);
        blocked = true;
        cfg.volume = .25f;
        feedback.open(owner, cfg);
        assertTrue(tracks.isEmpty());
    }

    @Test void preparationExpiresAt200ms() {
        cfg.enabled = true;
        feedback.open(owner, cfg);
        now = 199_999_999;
        feedback.tick(cfg);
        assertFalse(tracks.getFirst().stopped);
        now++;
        feedback.tick(cfg);
        assertTrue(tracks.getFirst().stopped);
    }

    @Test void longPlaybackIsCappedFromStartNotFromRequest() {
        cfg.enabled = true;
        cfg.open.sound = "custom.mp3";
        cfg.volume = .65f;
        cfg.open.pitch = 1.25f;
        feedback.open(owner, cfg);
        var track = tracks.getFirst();
        track.state = "STARTED";
        track.start = 175_000_000;
        now = track.start + 1_499_999_999;
        feedback.tick(cfg);
        assertFalse(track.stopped);
        now++;
        feedback.tick(cfg);
        assertTrue(track.stopped);
    }

    @Test void previousScreenCannotCancelReplacement() {
        cfg.enabled = true;
        feedback.open(owner, cfg);
        var next = new Object();
        feedback.open(next, cfg);
        feedback.stop(owner);
        assertTrue(tracks.getFirst().stopped);
        assertFalse(tracks.getLast().stopped);
        feedback.stop(next);
        assertTrue(tracks.getLast().stopped);
    }

    @Test void mutedChangedAndPreviewedCuesLoseOwnership() {
        cfg.enabled = true;
        for (Runnable change : List.<Runnable>of(() -> cfg.enabled = false, () -> cfg.open.enabled = false,
                () -> cfg.volume = 0, () -> cfg.open.sound = "other.mp3", () -> blocked = true)) {
            cfg.enabled = cfg.open.enabled = true;
            cfg.volume = 1f;
            feedback.open(owner, cfg);
            change.run();
            feedback.tick(cfg);
            assertTrue(tracks.getLast().stopped);
        }
        assertEquals(5, tracks.size());
    }

    @Test void failedFileBacksOffButCanRetryAfterRefresh() {
        cfg.enabled = true;
        cfg.open.sound = "bad.mp3";
        feedback.open(owner, cfg);
        tracks.getFirst().state = "FAILED";
        feedback.tick(cfg);
        now = 4_999_999_999L;
        feedback.open(owner, cfg);
        assertEquals(1, tracks.size());
        now++;
        feedback.open(owner, cfg);
        assertEquals(2, tracks.size());
        tracks.getLast().state = "FAILED";
        feedback.tick(cfg);
        feedback.retry();
        feedback.open(owner, cfg);
        assertEquals(3, tracks.size());
    }

    @Test void onlyEnabledAudibleOpeningFilesWarmAndDuplicatesCoalesce() {
        cfg.enabled = false;
        var config = new ModConfig();
        config.clickGuiSounds = cfg;
        cfg.open.sound = "open.mp3";
        cfg.slider.enabled = false;
        cfg.slider.sound = "unused.mp3";
        assertTrue(SoundRequest.configuredFiles(config).isEmpty());
        cfg.enabled = true;
        assertEquals(Set.of("open.mp3"), SoundRequest.configuredFiles(config));
        cfg.open.enabled = false;
        assertTrue(SoundRequest.configuredFiles(config).isEmpty());
        cfg.open.enabled = true;
        cfg.volume = 0;
        assertTrue(SoundRequest.configuredFiles(config).isEmpty());
        cfg.volume = .5f;
        config.mentionAlertBlock.mentionAlertSound = cfg.open.sound;
        assertEquals(Set.of("open.mp3"), SoundRequest.configuredFiles(config));
    }

    @Test void feedbackCannotStealSlotsAndIsFirstToYield() {
        var slots = new ArrayList<SoundPlayback>();
        var preview = SoundPlayback.reserve(slots, PlaybackPurpose.PREVIEW);
        preview.pending(new CompletableFuture<>());
        var ui = SoundPlayback.reserve(slots, PlaybackPurpose.OPEN);
        ui.pending(new CompletableFuture<>());
        var alert = SoundPlayback.reserve(slots, PlaybackPurpose.ALERT);
        alert.pending(new CompletableFuture<>());
        assertFalse(ui.isActive());
        assertTrue(preview.isActive());
        assertNull(SoundPlayback.reserve(slots, PlaybackPurpose.OPEN));
        assertEquals(List.of(preview, alert), slots);
        var second = SoundPlayback.reserve(slots, PlaybackPurpose.ALERT);
        second.pending(new CompletableFuture<>());
        assertNull(SoundPlayback.reserve(slots, PlaybackPurpose.OPEN));
        assertTrue(alert.isActive());
        assertTrue(second.isActive());
    }

    @Test void clickHasItsOwnDeadlineAndStopsLongTracksAfter350ms() {
        cfg.enabled = true;
        cfg.open.enabled = false;
        cfg.click.sound = "tap.mp3";
        cfg.click.pitch = 1.55f;
        feedback.click(owner, cfg);
        now = 99_999_999;
        feedback.tick(cfg);
        assertFalse(tracks.getFirst().stopped);
        now++;
        feedback.tick(cfg);
        assertTrue(tracks.getFirst().stopped);
        feedback.click(owner, cfg);
        var track = tracks.getLast();
        track.state = "STARTED";
        track.start = now;
        now += 349_999_999;
        feedback.tick(cfg);
        assertFalse(track.stopped);
        now++;
        feedback.tick(cfg);
        assertTrue(track.stopped);
    }

    @Test void rapidClicksReplaceOpeningAndEachOtherWithoutGlobalCooldown() {
        cfg.enabled = true;
        feedback.open(owner, cfg);
        cfg.click.enabled = false;
        feedback.click(owner, cfg);
        assertFalse(tracks.getFirst().stopped);
        cfg.click.enabled = true;
        for (int i = 0; i < 20; i++) {
            now += 1_000_000;
            feedback.click(owner, cfg);
        }
        assertEquals(21, tracks.size());
        assertEquals(1, tracks.stream().filter(Track::isActive).count());
        cfg.click.enabled = false;
        feedback.tick(cfg);
        assertTrue(tracks.getLast().stopped);
    }

    @Test void audibleSliderWarmsAndDeduplicatesWithOtherCues() {
        var config = new ModConfig();
        config.clickGuiSounds = cfg;
        cfg.enabled = true;
        cfg.click.sound = "tap.mp3";
        cfg.slider.sound = "step.mp3";
        assertEquals(Set.of("step.mp3", "tap.mp3"), SoundRequest.configuredFiles(config));
        cfg.slider.sound = cfg.click.sound;
        assertEquals(Set.of("tap.mp3"), SoundRequest.configuredFiles(config));
        cfg.open.sound = "tap.mp3";
        assertEquals(Set.of("tap.mp3"), SoundRequest.configuredFiles(config));
        cfg.open.enabled = cfg.click.enabled = cfg.slider.enabled = false;
        assertTrue(SoundRequest.configuredFiles(config).isEmpty());
        cfg.slider.enabled = true;
        cfg.volume = 0;
        assertTrue(SoundRequest.configuredFiles(config).isEmpty());
    }

    @Test void sliderDropsDenseStepsAndLimitsDurationFromStart() {
        cfg.enabled = true;
        cfg.slider.sound = "step.mp3";
        cfg.slider.pitch = 1.25f;
        assertTrue(feedback.slider(owner, cfg));
        var first = tracks.getFirst();
        first.state = "PLAYING";
        now = 49_999_999;
        assertFalse(feedback.slider(owner, cfg));
        assertFalse(first.stopped);
        now++;
        assertTrue(feedback.slider(owner, cfg));
        assertTrue(first.stopped);
        var next = tracks.getLast();
        next.state = "PLAYING";
        next.start = now + 10_000_000;
        now = next.start + 149_999_999;
        feedback.tick(cfg);
        assertFalse(next.stopped);
        now++;
        feedback.tick(cfg);
        assertTrue(next.stopped);
        assertEquals(2, tracks.size());
    }

    @Test void delayedStartExtendsSliderCooldown() {
        cfg.enabled = true;
        assertTrue(feedback.slider(owner, cfg));
        var track = tracks.getFirst();
        track.start = 48_000_000;
        track.state = "PLAYING";
        now = 97_999_999;
        assertFalse(feedback.slider(owner, cfg));
        assertFalse(track.stopped);
        now++;
        assertTrue(feedback.slider(owner, cfg));
    }

    @Test void busyPlayerIsRateLimitedEvenWhenNoStepWasAccepted() {
        cfg.enabled = true;
        int[] attempts = {0};
        var busy = new ClickGuiFeedback(() -> now, () -> false, (id, volume, pitch, purpose) -> {
            attempts[0]++;
            return new SoundPlayback("BUSY");
        });
        for (now = 0; now < 100_000_000; now += 1_000_000) assertFalse(busy.slider(owner, cfg));
        assertEquals(2, attempts[0]);
    }

    @Test void pendingSliderExpiresAndNeverReplaysOnTick() {
        cfg.enabled = true;
        assertTrue(feedback.slider(owner, cfg));
        now = 50_000_000;
        feedback.tick(cfg);
        assertTrue(tracks.getFirst().stopped);
        now *= 5;
        feedback.tick(cfg);
        assertEquals(1, tracks.size());
    }

    @Test void blockedSliderDoesNotSpendCooldownOrInterruptClicks() {
        cfg.enabled = false;
        assertFalse(feedback.slider(owner, cfg));
        cfg.enabled = true;
        blocked = true;
        assertFalse(feedback.slider(owner, cfg));
        blocked = false;
        cfg.volume = 0;
        assertFalse(feedback.slider(owner, cfg));
        cfg.volume = .25f;
        cfg.slider.enabled = false;
        feedback.click(owner, cfg);
        assertFalse(feedback.slider(owner, cfg));
        assertFalse(tracks.getFirst().stopped);
        cfg.slider.enabled = true;
        assertTrue(feedback.slider(owner, cfg));
        assertTrue(tracks.getFirst().stopped);
        feedback.stop(owner);
        assertTrue(tracks.getLast().stopped);
    }

    @Test void occupiedSlotsProtectBothAlertsAndPreviewsFromClicks() {
        var slots = new ArrayList<SoundPlayback>();
        for (var purpose : List.of(PlaybackPurpose.ALERT, PlaybackPurpose.PREVIEW))
            SoundPlayback.reserve(slots, purpose).pending(new CompletableFuture<>());
        assertNull(SoundPlayback.reserve(slots, PlaybackPurpose.CLICK));
        assertNull(SoundPlayback.reserve(slots, PlaybackPurpose.SLIDER));
        assertTrue(slots.stream().allMatch(SoundPlayback::isActive));
    }
}
