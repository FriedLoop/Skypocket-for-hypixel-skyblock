package dev.skypocket.sound;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static dev.skypocket.sound.SoundPreview.State.*;
import static org.junit.jupiter.api.Assertions.*;

class SoundPreviewTest {
    private long now;
    private boolean muted;
    private final Object a = new Object(), b = new Object();
    private final List<Fake> played = new ArrayList<>();
    private final SoundPreview preview = new SoundPreview(() -> now, () -> muted, (id, gain, pitch) -> {
        var fake = new Fake(gain, pitch);
        played.add(fake);
        return fake;
    });

    private static final class Fake implements SoundPreview.Track {
        boolean stopped;
        String state = "PENDING";
        final float volume, pitch;
        Fake(float volume, float pitch) { this.volume = volume; this.pitch = pitch; }
        @Override public boolean isActive() { return !stopped && state.equals("STARTED"); }
        @Override public String state() { return state; }
        @Override public void stop() { stopped = true; }
    }

    @Test void longPreviewSurvivesPreparationDeadlineAndEndsNaturally() {
        preview.toggle(a, "demo", 1, 1);
        Fake f = played.getFirst();
        now = 149_999_999;
        preview.tick();
        assertEquals(PENDING, preview.state(a, "demo"));
        now++;
        preview.tick();
        assertEquals(LOADING, preview.state(a, "demo"));
        now = 2_900_000_000L;
        f.state = "STARTED";
        now += 12_000_000_000L;
        preview.tick();
        assertEquals(PLAYING, preview.state(a, "demo"));
        assertFalse(f.stopped);
        f.state = "ENDED";
        preview.tick();
        assertFalse(f.stopped);
        assertEquals(IDLE, preview.state(a, "demo"));
    }

    @Test void stalledDecodeIsCancelledEvenBeforeCallback() {
        preview.toggle(a, "a.mp3", 1, 1);
        now = 3_000_000_000L;
        preview.tick();
        assertTrue(played.getFirst().stopped);
        assertEquals(EXPIRED, preview.state(a, "a.mp3"));
        preview.toggle(a, "a.mp3", 1, 1);
        assertEquals(PENDING, preview.state(a, "a.mp3"));
        assertEquals(2, played.size());
    }

    @Test void replacementAndOldPageDisposalRespectIdentity() {
        preview.toggle(a, "a", 1, 1);
        preview.toggle(a, "b", 2, 0.5f);
        assertTrue(played.getFirst().stopped);
        preview.toggle(b, "b", 0.37f, 1.65f);
        assertTrue(played.get(1).stopped);
        assertEquals(3, played.size());
        assertEquals(0.37f, played.getLast().volume);
        assertEquals(1.65f, played.getLast().pitch);
        preview.stop(a);
        assertFalse(played.getLast().stopped);
        assertEquals(IDLE, preview.state(a, "b"));
        preview.toggle(b, "b", 1, 1);
        assertTrue(played.getLast().stopped);
        assertEquals(3, played.size());
    }

    @Test void cancellationRejectsLatePcmWithoutStoppingUnrelatedAlert() {
        var pending = new CompletableFuture<Void>();
        var alert = new CompletableFuture<Void>();
        var other = new SoundPlayback("PENDING");
        other.pending(alert);
        var handle = new SoundPlayback("PENDING");
        handle.pending(pending);
        var session = new SoundPreview(() -> now, () -> false, (id, gain, pitch) -> handle);
        session.toggle(a, "file.mp3", 1, 1);
        session.clear();
        assertTrue(pending.isCancelled());
        assertFalse(handle.accept(5, 5));
        assertTrue(other.isActive());
        assertFalse(alert.isCancelled());
    }

    @Test void silenceSkipsEngineAndErrorExpires() {
        preview.toggle(a, "a", 0, 1);
        assertEquals(MUTED, preview.state(a, "a"));
        muted = true;
        preview.toggle(a, "a", 1, 1);
        assertTrue(played.isEmpty());
        assertEquals(MUTED, preview.state(a, "a"));
        now = 2_000_000_000L;
        preview.tick();
        assertEquals(IDLE, preview.state(a, "a"));
    }

    @Test void failedAndEvictedTracksHaveDistinctOutcomes() {
        for (String reason : List.of("BUSY", "UNAVAILABLE", "NOT_STARTED", "EXPIRED", "FAILED · corrupt",
                "STOPPED", "CANCELLED", "ENDED")) {
            preview.toggle(a, "a", 1, 1);
            played.getLast().state = reason;
            preview.tick();
            assertEquals(switch (reason) {
                case "BUSY" -> BUSY;
                case "UNAVAILABLE" -> UNAVAILABLE;
                case "NOT_STARTED" -> NOT_STARTED;
                case "EXPIRED" -> EXPIRED;
                case "FAILED · corrupt" -> FAILED;
                default -> IDLE;
            }, preview.state(a, "a"));
        }
    }
}
