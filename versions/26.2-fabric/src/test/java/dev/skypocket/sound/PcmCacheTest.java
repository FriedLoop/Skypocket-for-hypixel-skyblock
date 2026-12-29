package dev.skypocket.sound;

import dev.skypocket.config.ModConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.Set;
import java.util.concurrent.*;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.*;

class PcmCacheTest {
    @TempDir Path dir;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final PcmCache cache = new PcmCache(worker);

    @AfterEach void close() {
        worker.shutdownNow();
        worker.close();
    }

    private Path sample(String name) throws Exception {
        try (var in = getClass().getResourceAsStream("/sound/test1.mp3")) {
            Path file = dir.resolve(name + ".mp3");
            Files.copy(in, file);
            return file;
        }
    }

    @Test void flushReportsDetachedEntriesAndPendingJobsButKeepsPlaybackAndCounters() throws Exception {
        var file = sample("playing");
        try (var stream = cache.open(file).get(5, SECONDS)) {
            var before = cache.stats();
            assertEquals(before, cache.stats());
            var gate = new CountDownLatch(1);
            worker.submit(() -> gate.await(5, SECONDS));
            try {
                var pending = cache.warm(sample("pending"));
                var reset = cache.reset(true);
                assertEquals(new PcmCache.Reset(1, before.bytes(), 1), reset);
                assertTrue(pending.isCompletedExceptionally());
                assertEquals(0, cache.stats().entries());
                assertEquals(before.decodes(), cache.stats().decodes());
                assertEquals(new PcmCache.Reset(0, 0, 0), cache.reset(true));
                assertTrue(stream.read(512).hasRemaining());
            } finally {
                gate.countDown();
            }
        }
    }

    @Test void foregroundPlaybackDoesNotWaitForUnrelatedWarmup() throws Exception {
        Path slow = sample("slow");
        Path alert = sample("alert");
        var clip = PcmAudioStream.decodeClip(slow);
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var clips = new PcmCache(pool, file -> {
                if (file.equals(slow)) {
                    entered.countDown();
                    try {
                        if (!release.await(5, SECONDS)) throw new AssertionError("playback stalled");
                    } catch (InterruptedException e) {
                        throw new AssertionError(e);
                    }
                }
                return clip;
            }, 2, clip.bytes() * 2L);
            var warm = new SoundWarmup(name -> clips.warm(dir.resolve(name)));
            warm.update(new java.util.LinkedHashSet<>(java.util.List.of("slow.mp3", "alert.mp3")), false);
            warm.tick(false);
            try {
                assertTrue(entered.await(5, SECONDS));
                warm.tick(false);
                assertEquals(1, clips.stats().pending());
                try (var stream = clips.open(alert).get(3, SECONDS)) {
                    assertTrue(stream.read(512).hasRemaining());
                    assertEquals(1, clips.stats().pending());
                }
            } finally {
                release.countDown();
            }
        }
    }

    @Test void tenDistinctFilesWarmSeriallyWithoutOverflowingTwoWorkersAndFourWaitingSlots() throws Exception {
        var files = new java.util.LinkedHashSet<String>();
        for (int i = 0; i < 10; i++) files.add(sample("clip" + i).getFileName().toString());
        try (var pool = new ThreadPoolExecutor(2, 2, 1, SECONDS, new ArrayBlockingQueue<>(4))) {
            var clips = new PcmCache(pool);
            var jobs = new java.util.ArrayList<CompletableFuture<Void>>();
            var warm = new SoundWarmup(name -> {
                var job = clips.warm(dir.resolve(name));
                jobs.add(job);
                return job;
            });
            warm.update(files, false);
            for (int i = 1; i <= 10; i++) {
                warm.tick(false);
                assertEquals(i, jobs.size());
                assertTrue(clips.stats().pending() <= 1);
                jobs.getLast().get(5, SECONDS);
            }
            warm.tick(false);
            assertEquals(0, warm.remaining());
            assertEquals(10, clips.stats().decodes());
            assertEquals(0, clips.stats().rejected());
            assertTrue(clips.stats().bytes() <= PcmCache.MAX_BYTES);
        }
    }

    @Test void directoryRefreshPrunesDeletedAndChangedFilesOnly() throws Exception {
        var changed = sample("change");
        var missing = sample("missing");
        var stable = sample("stable");
        for (Path file : java.util.List.of(changed, missing, stable)) cache.warm(file).get(5, SECONDS);
        Files.delete(missing);
        Files.writeString(changed, "new");
        cache.pruneChanged(dir);
        assertEquals(1, cache.stats().entries());
        cache.warm(stable).get(5, SECONDS);
        assertEquals(1, cache.stats().hits());
    }

    @Test void concurrentWarmAndPlaybackShareOneJobWithIndependentCursors() throws Exception {
        Path file = sample("a");
        var gate = new CountDownLatch(1);
        worker.submit(() -> gate.await(5, SECONDS));
        var warm = cache.warm(file);
        var abandoned = cache.open(file);
        var a = cache.open(file);
        var b = cache.open(dir.resolve("./a.mp3"));
        abandoned.cancel(true);
        gate.countDown();
        warm.get(5, SECONDS);
        try (var first = a.get(5, SECONDS); var second = b.get(5, SECONDS)) {
            var head = first.read(512);
            assertTrue(head.isReadOnly());
            first.close();
            assertEquals(head, second.read(512));
            cache.reset(true);
            assertNotNull(second.read(512));
        }
        assertEquals(3, cache.stats().joined());
        assertEquals(1, cache.stats().decodes());
        assertEquals(0, cache.stats().bytes());
    }

    @Test void invalidatedDecoderCannotRepopulateAfterCancellation() throws Exception {
        Path file = sample("a");
        var clip = PcmAudioStream.decodeClip(file);
        var entered = new CountDownLatch(1);
        var delayed = new PcmCache(worker, f -> {
            entered.countDown();
            try { Thread.sleep(5000); } catch (InterruptedException ignored) {}
            return clip;
        }, 2, clip.bytes());
        var old = delayed.open(file);
        assertTrue(entered.await(5, SECONDS));
        delayed.invalidate(file);
        worker.submit(() -> {}).get(5, SECONDS);
        assertTrue(old.isCompletedExceptionally());
        assertEquals(0, delayed.stats().entries());
        assertEquals(0, delayed.stats().pending());
    }

    @Test void resetRetainsCompletedButCancelsPending() throws Exception {
        Path file = sample("a");
        cache.warm(file).get(5, SECONDS);
        var gate = new CountDownLatch(1);
        worker.submit(() -> gate.await(5, SECONDS));
        var pending = cache.open(sample("b"));
        cache.reset(false);
        gate.countDown();
        assertTrue(pending.isCompletedExceptionally());
        cache.warm(file).get(5, SECONDS);
        assertEquals(1, cache.stats().hits());
        assertEquals(1, cache.stats().decodes());
    }

    @Test void leastRecentlyUsedIsEvictedByEitherLimit() throws Exception {
        Path a = sample("a"), b = sample("b"), c = sample("c");
        int size = PcmAudioStream.decodeClip(a).bytes();
        for (int limit : new int[]{2, 32}) {
            var bounded = new PcmCache(worker, PcmAudioStream::decodeClip, limit, limit == 2 ? size * 3 : size * 2);
            for (Path f : new Path[]{a,b,a,c,a,b}) bounded.warm(f).get(5, SECONDS);
            assertEquals(4, bounded.stats().decodes());
            assertEquals(2, bounded.stats().evictions());
            assertEquals(2 * size, bounded.stats().bytes());
        }
    }

    @Test void oversizedClipPlaysWithoutRetention() throws Exception {
        var tiny = new PcmCache(worker, PcmAudioStream::decodeClip, 32, 1);
        try (var audio = tiny.open(sample("a")).get(5, SECONDS)) {
            assertNotNull(audio.read(512));
            assertEquals(0, tiny.stats().bytes());
        }
    }

    @Test void timestampAndExplicitImportBothInvalidate() throws Exception {
        Path file = sample("a");
        cache.warm(file).get(5, SECONDS);
        Files.setLastModifiedTime(file, FileTime.fromMillis(100000));
        cache.warm(file).get(5, SECONDS);
        cache.invalidate(file);
        cache.warm(file).get(5, SECONDS);
        assertEquals(3, cache.stats().decodes());
    }

    @Test void failureNeverServesOldClipOrPoisonsRetry() throws Exception {
        Path file = sample("a");
        cache.warm(file).get(5, SECONDS);
        Files.delete(file);
        assertThrows(ExecutionException.class, () -> cache.open(file).get(5, SECONDS));
        assertEquals(0, cache.stats().bytes());
        Files.createFile(file);
        assertThrows(ExecutionException.class, () -> cache.open(file).get(5, SECONDS));
        Files.delete(file);
        cache.warm(sample("a")).get(5, SECONDS);
        assertEquals(2, cache.stats().failed());
        assertEquals(1, cache.stats().entries());
    }

    @Test void changeDuringDecodeIsRejected() throws Exception {
        var changing = new PcmCache(worker, f -> {
            var clip = PcmAudioStream.decodeClip(f);
            Files.writeString(f, "changed");
            return clip;
        }, 1, PcmCache.MAX_BYTES);
        var result = changing.open(sample("a"));
        assertThrows(ExecutionException.class, () -> result.get(5, SECONDS));
        assertEquals(0, changing.stats().entries());
    }

    @Test void saturationRejectsWithoutLeavingPhantomJob() throws Exception {
        try (var pool = new ThreadPoolExecutor(1,1,1,SECONDS,new ArrayBlockingQueue<>(1))) {
            var gate = new CountDownLatch(1);
            pool.submit(() -> gate.await(5, SECONDS));
            var busy = new PcmCache(pool);
            var first = busy.warm(sample("a"));
            Path b = sample("b");
            var rejected = busy.open(b);
            gate.countDown();
            assertInstanceOf(RejectedExecutionException.class,
                    assertThrows(ExecutionException.class, () -> rejected.get(5, SECONDS)).getCause());
            first.get(5, SECONDS);
            busy.warm(b).get(5, SECONDS);
            assertEquals(1, busy.stats().rejected());
            assertEquals(0, busy.stats().pending());
        }
    }

    @Test void onlyValidAudibleConfiguredFilesAreWarmedOnce() {
        var cfg = new ModConfig();
        cfg.mentionAlertBlock.mentionAlertSound = "a.mp3";
        cfg.mentionAlertBlock.mentionAlertVolume = 1;
        cfg.miningAbilityReminderBlock.miningAbilityReminderSound = "a.mp3";
        cfg.miningAbilityReminderBlock.miningAbilityReminderVolume = 1;
        cfg.miningBreakPredictBlock.miningBreakSound = "../b.mp3";
        cfg.miningBreakPredictBlock.miningBreakSoundVolume = 1;
        assertEquals(Set.of("a.mp3"), SoundRequest.configuredFiles(cfg));
        cfg.mentionAlertBlock.mentionAlertVolume = 0;
        cfg.miningAbilityReminderBlock.miningAbilityReminderSound = SoundManager.DEFAULT_SOUND;
        cfg.miningBreakPredictBlock.miningBreakSound = "b.mp3";
        assertEquals(Set.of("b.mp3"), SoundRequest.configuredFiles(cfg));
    }

    @Test void onlyIdenticalLiveAlertsCoalesceAndDeadlinesDiffer() {
        var alert = new SoundPlayback("PENDING");
        var request = SoundRequest.parse("a.mp3", 1, 1);
        alert.pending(new CompletableFuture<>());
        alert.markAlert(request, 0);
        assertTrue(alert.duplicate(request, 49_999_999));
        assertFalse(alert.duplicate(request, 50_000_000));
        assertFalse(alert.duplicate(SoundRequest.parse("a.mp3", 1, 2), 1));
        alert.stop();
        assertFalse(alert.duplicate(request, 2));
        assertFalse(PlaybackPurpose.ALERT.expired(499_999_999));
        assertTrue(PlaybackPurpose.ALERT.expired(500_000_000));
        assertFalse(PlaybackPurpose.PREVIEW.expired(500_000_000));
        assertTrue(PlaybackPurpose.PREVIEW.expired(3_000_000_000L));
    }
}
