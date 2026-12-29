package dev.skypocket.sound;

import dev.skypocket.config.ModConfig;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;

import static org.junit.jupiter.api.Assertions.*;

class SoundWarmupTest {
    private final List<String> submitted = new ArrayList<>();
    private final List<CompletableFuture<Void>> jobs = new ArrayList<>();
    private final SoundWarmup warm = new SoundWarmup(name -> {
        submitted.add(name);
        var job = new CompletableFuture<Void>();
        jobs.add(job);
        return job;
    });

    @Test void manualReportTracksOnlyTheRequestedFilesAcrossChangesAndRetries() {
        var reports = new ArrayList<SoundWarmup.Result>();
        warm.update(new LinkedHashSet<>(List.of("ok", "bad", "removed")), true);
        assertEquals(3, warm.configuredCount());
        warm.observe(reports::add);
        warm.tick(false);
        jobs.getFirst().completeExceptionally(new RejectedExecutionException());
        warm.tick(true);
        warm.update(Set.of("ok", "bad", "extra"), false);
        warm.tick(false);
        assertEquals("bad", submitted.getLast());
        jobs.getLast().completeExceptionally(new java.io.IOException());
        warm.tick(false);
        assertTrue(reports.isEmpty());
        jobs.getLast().complete(null);
        warm.tick(false);
        assertEquals(List.of(new SoundWarmup.Result(1, 1, 1)), reports);
        assertFalse(warm.reporting());
        jobs.getLast().complete(null);
        warm.tick(false);
        assertEquals(1, reports.size());
    }

    @Test void cancelledOrSupersededWarmupDoesNotAnnounceStaleResults() {
        warm.update(Set.of("a"), true);
        warm.observe(r -> fail("superseded"));
        warm.tick(false);
        warm.update(Set.of("a"), true);
        warm.observe(r -> fail("cancelled"));
        warm.clear();
        jobs.getFirst().complete(null);
        warm.tick(false);
        assertFalse(warm.reporting());
        assertEquals(0, warm.remaining());
    }

    @Test void removingAllFilesFinishesManualReportEvenWithNoWorkRemaining() {
        warm.update(Set.of("a", "b"), true);
        var reports = new ArrayList<SoundWarmup.Result>();
        warm.observe(reports::add);
        warm.update(Set.of(), false);
        assertEquals(0, warm.remaining());
        warm.tick(true);
        assertEquals(List.of(new SoundWarmup.Result(0, 0, 2)), reports);
    }

    @Test void editsDropObsoleteWaitingFilesButDoNotCancelJoinedPlayback() {
        warm.update(new LinkedHashSet<>(List.of("a", "b")), false);
        warm.tick(false);
        warm.update(Set.of("c"), false);
        warm.tick(false);
        assertEquals(List.of("a"), submitted);
        assertFalse(jobs.getFirst().isCancelled());
        jobs.getFirst().complete(null);
        warm.tick(false);
        assertEquals(List.of("a", "c"), submitted);
        jobs.getLast().complete(null);
        warm.tick(false);
        warm.update(Set.of("c"), false);
        assertEquals(0, warm.remaining());
        warm.update(Set.of("c"), true);
        assertEquals(1, warm.remaining());
    }

    @Test void forcedWarmRechecksFileCompletedBetweenTicksButJoinsLiveJob() {
        warm.update(Set.of("same"), true);
        warm.tick(false);
        warm.update(Set.of("same"), true);
        assertEquals(1, warm.remaining());
        jobs.getFirst().complete(null);
        warm.update(Set.of("same"), true);
        warm.tick(false);
        assertEquals(List.of("same", "same"), submitted);
    }

    @Test void busyWaitsAndRejectionRetriesButBadFilesDoNotLoop() {
        warm.update(Set.of("missing"), false);
        warm.tick(true);
        assertTrue(jobs.isEmpty());
        warm.tick(false);
        jobs.getFirst().completeExceptionally(new RejectedExecutionException());
        warm.tick(true);
        assertEquals(1, jobs.size());
        warm.tick(false);
        assertEquals(2, jobs.size());
        jobs.getLast().completeExceptionally(new java.io.IOException());
        for (int i = 0; i < 10; i++) warm.tick(false);
        assertEquals(0, warm.remaining());
        assertEquals(2, jobs.size());
    }

    @Test void resetAndLateCompletionsCannotContaminateNextBatch() {
        warm.update(Set.of("old", "other"), true);
        warm.tick(false);
        warm.clear();
        warm.update(Set.of("new"), true);
        warm.tick(false);
        jobs.getFirst().completeExceptionally(new RejectedExecutionException());
        warm.tick(false);
        assertEquals(1, warm.remaining());
        jobs.getLast().cancel(false);
        warm.tick(false);
        assertEquals(0, warm.remaining());
        assertEquals(2, jobs.size());
    }

    @Test void allTenSourcesWarmOnceAndMutedBlazeFilesDropOut() {
        var cfg = new ModConfig();
        cfg.mentionAlertBlock.mentionAlertSound = "chat.mp3";
        cfg.miningAbilityReminderBlock.miningAbilityReminderSound = "skill.mp3";
        cfg.miningBreakPredictBlock.miningBreakSound = "break.mp3";
        cfg.legendarySeaCreatureWarningBlock.warningAudio.sound = "sea.mp3";
        cfg.clickGuiSounds.enabled = true;
        cfg.clickGuiSounds.open.sound = "open.mp3";
        cfg.clickGuiSounds.click.sound = "click.mp3";
        cfg.clickGuiSounds.slider.sound = "slider.mp3";
        var b = cfg.blazeSlayerHelperBlock;
        b.switchAudio.sound = "weapon.mp3";
        b.pillarAudio.sound = "pillar.mp3";
        b.pitAudio.sound = "pit.mp3";
        assertEquals(10, SoundRequest.configuredFiles(cfg).size());
        b.pillarAudio.volume = 0;
        b.pitAudio.sound = "weapon.mp3";
        assertEquals(8, SoundRequest.configuredFiles(cfg).size());
        assertFalse(SoundRequest.configuredFiles(cfg).contains("pillar.mp3"));
    }

    @Test void concurrentCombatCuesKeepTwoNewestAndProtectThemFromPreview() {
        var slots = new ArrayList<SoundPlayback>();
        var preview = SoundPlayback.reserve(slots, PlaybackPurpose.PREVIEW);
        preview.pending(new CompletableFuture<>());
        var b = new ModConfig().blazeSlayerHelperBlock;
        for (var cue : List.of(b.switchAudio, b.pillarAudio, b.pitAudio)) {
            var request = SoundRequest.parse("same.mp3", cue.volume, cue.pitch);
            assertFalse(slots.stream().anyMatch(s -> s.duplicate(request, 1)));
            var alert = SoundPlayback.reserve(slots, PlaybackPurpose.ALERT);
            alert.pending(new CompletableFuture<>());
            alert.markAlert(request, 0);
        }
        assertFalse(preview.isActive());
        assertEquals(2, slots.size());
        assertTrue(slots.getFirst().duplicate(SoundRequest.parse("same.mp3", 1, 1.8f), 1));
        assertTrue(slots.getLast().duplicate(SoundRequest.parse("same.mp3", .8f, .7f), 1));
        assertNull(SoundPlayback.reserve(slots, PlaybackPurpose.PREVIEW));
        assertNull(SoundPlayback.reserve(slots, PlaybackPurpose.CLICK));
    }

    @Test void seaFilesCanPreviewWhileDisabledButNeverDuplicateOrWarmAtZeroGain() {
        var cfg = new ModConfig();
        var sea = cfg.legendarySeaCreatureWarningBlock;
        sea.warningSoundEnabled = false;
        sea.warningAudio.sound = "test.mp3";
        assertEquals(Set.of("test.mp3"), SoundRequest.configuredFiles(cfg));
        sea.warningAudio.volume = 0;
        assertTrue(SoundRequest.configuredFiles(cfg).isEmpty());
        sea.warningAudio.volume = 1;
        cfg.mentionAlertBlock.mentionAlertSound = "test.mp3";
        assertEquals(Set.of("test.mp3"), SoundRequest.configuredFiles(cfg));
    }
}
