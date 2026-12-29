package dev.skypocket.sound;

import dev.skypocket.i18n.Localization;
import dev.skypocket.sound.SoundImportException.Reason;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

class SoundPickerTest {
    private final ArrayDeque<Runnable> client = new ArrayDeque<>();
    private final ArrayDeque<Runnable> worker = new ArrayDeque<>();
    @org.junit.jupiter.api.io.TempDir Path root;
    private final List<SoundImport.Result> reports = new ArrayList<>();
    private final List<Path> invalidated = new ArrayList<>();
    private final AtomicInteger scans = new AtomicInteger(), opens = new AtomicInteger();
    private boolean valid = true;

    private SoundImport open(Supplier<CompletableFuture<Path>> dialog) {
        var job = new SoundImport(root.resolve("library"), client::add, worker::add, () -> valid,
                scans::incrementAndGet, invalidated::add, reports::add);
        job.pick(() -> {
            opens.incrementAndGet();
            return dialog.get();
        });
        return job;
    }

    private Path sample() throws Exception {
        Path file = root.resolve("提醒.MP3");
        try (var in = getClass().getResourceAsStream("/sound/test1.mp3")) {
            java.nio.file.Files.copy(in, file);
        }
        return file;
    }

    private void complete() {
        client.remove().run();
        worker.remove().run();
        client.remove().run();
    }

    @org.junit.jupiter.api.AfterEach void clear() {
        SoundImport.cancelActive();
        while (!client.isEmpty() || !worker.isEmpty()) {
            if (!client.isEmpty()) client.remove().run();
            if (!worker.isEmpty()) worker.remove().run();
        }
    }

    @Test void oneDialogUntilCopyFinishesAndCancellationIsSilent() throws Exception {
        var pick = new CompletableFuture<Path>();
        open(() -> pick);
        open(() -> pick);
        assertEquals(1, opens.get());
        pick.complete(sample());
        assertTrue(worker.isEmpty());
        client.remove().run();
        open(() -> pick);
        assertEquals(1, opens.get());
        worker.remove().run();
        client.remove().run();
        assertEquals(SoundImport.Status.IMPORTED, reports.getLast().status());
        assertEquals(1, scans.get());
        assertEquals(1, invalidated.size());
        open(() -> CompletableFuture.completedFuture(null));
        client.remove().run();
        assertEquals(SoundImport.Status.CANCELLED, reports.getLast().status());
        assertTrue(worker.isEmpty());
        assertEquals(2, opens.get());
    }

    @Test void nativeLinkageAndAsyncFailureReleaseTheDialogGuard() {
        open(() -> { throw new UnsatisfiedLinkError("unavailable"); });
        client.remove().run();
        open(() -> CompletableFuture.failedFuture(new IllegalStateException("SDL")));
        client.remove().run();
        assertEquals(2, reports.size());
        assertTrue(reports.stream().allMatch(r -> r.status() == SoundImport.Status.PICKER_ERROR));
        assertTrue(worker.isEmpty());
    }

    @Test void callbackAfterScreenCloseOrShutdownCannotImport() {
        var pick = new CompletableFuture<Path>();
        open(() -> pick);
        valid = false;
        pick.complete(Path.of("late.mp3"));
        client.remove().run();
        assertTrue(worker.isEmpty());
        assertTrue(reports.isEmpty());
        valid = true;
        open(() -> CompletableFuture.completedFuture(null));
        client.remove().run();
        assertEquals(2, opens.get());
    }

    @Test void cancelBeforeValidationDropsWork() throws Exception {
        var file = sample();
        var job = open(() -> CompletableFuture.completedFuture(file));
        client.remove().run();
        job.cancel();
        worker.remove().run();
        client.remove().run();
        assertTrue(reports.isEmpty());
        assertTrue(invalidated.isEmpty());
        assertFalse(java.nio.file.Files.exists(root.resolve("library")));
    }

    @Test void closedAfterCommitStillRescansWithoutUpdatingOldView() throws Exception {
        var file = sample();
        var job = open(() -> CompletableFuture.completedFuture(file));
        client.remove().run();
        worker.remove().run();
        job.cancel();
        client.remove().run();
        assertEquals(1, scans.get());
        assertTrue(reports.isEmpty());
        assertEquals(1, invalidated.size());
    }

    private SoundImport conflict() throws Exception {
        var file = sample();
        java.nio.file.Files.createDirectory(root.resolve("library"));
        java.nio.file.Files.writeString(root.resolve("library").resolve(file.getFileName()), "old");
        var job = open(() -> CompletableFuture.completedFuture(file));
        complete();
        assertEquals(SoundImport.Status.CONFLICT, reports.getLast().status());
        assertTrue(worker.isEmpty());
        return job;
    }

    @Test void cancellationAtConflictReleasesGuard() throws Exception {
        var job = conflict();
        open(() -> CompletableFuture.completedFuture(null));
        assertEquals(1, opens.get());
        job.cancel();
        open(() -> CompletableFuture.completedFuture(null));
        assertEquals(2, opens.get());
        assertTrue(invalidated.isEmpty());
    }

    @Test void explicitReplacementOnlyCommitsOnce() throws Exception {
        var job = conflict();
        job.resolve(SoundImport.Choice.REPLACE);
        job.resolve(SoundImport.Choice.KEEP_BOTH);
        worker.remove().run();
        client.remove().run();
        assertEquals(SoundImport.Status.REPLACED, reports.getLast().status());
        assertEquals(1, invalidated.size());
        assertTrue(worker.isEmpty());
    }

    @Test void reloadDuringConfirmationCancelsWithoutWriting() throws Exception {
        var job = conflict();
        SoundImport.cancelActive();
        job.resolve(SoundImport.Choice.REPLACE);
        assertEquals(SoundImport.Status.CANCELLED, reports.getLast().status());
        assertTrue(invalidated.isEmpty());
        assertTrue(worker.isEmpty());
    }

    @Test void sameFileRescansWithoutInvalidatingPcm() throws Exception {
        var dir = java.nio.file.Files.createDirectory(root.resolve("library"));
        var file = java.nio.file.Files.move(sample(), dir.resolve("通知.mp3"));
        open(() -> CompletableFuture.completedFuture(file));
        complete();
        assertEquals(SoundImport.Status.EXISTING, reports.getLast().status());
        assertEquals(1, scans.get());
        assertTrue(invalidated.isEmpty());
    }

    private SoundImport askDelete(String name) {
        var job = new SoundImport(root, client::add, worker::add, () -> valid,
                scans::incrementAndGet, invalidated::add, reports::add);
        job.prepareDelete(name);
        worker.remove().run();
        client.remove().run();
        return job;
    }

    @Test void deleteOnlyRemovesConfirmedLocalCopy() throws Exception {
        var file = sample();
        var original = java.nio.file.Files.copy(file, root.resolve("source.mp3"));
        var job = askDelete(file.getFileName().toString());
        assertTrue(java.nio.file.Files.exists(file));
        assertEquals(SoundImport.Status.CONFLICT, reports.getLast().status());
        job.confirmDelete();
        worker.remove().run();
        client.remove().run();
        assertEquals(SoundImport.Status.DELETED, reports.getLast().status());
        assertTrue(java.nio.file.Files.notExists(file));
        assertTrue(java.nio.file.Files.exists(original));
        assertEquals(List.of(file), invalidated);
        assertEquals(1, scans.get());
    }

    @Test void deletionFailsClosedWhenFileChanges() throws Exception {
        var file = sample();
        var job = askDelete(file.getFileName().toString());
        java.nio.file.Files.writeString(file, "replacement");
        job.confirmDelete();
        worker.remove().run();
        client.remove().run();
        assertEquals(SoundImport.Status.ERROR, reports.getLast().status());
        assertEquals("replacement", java.nio.file.Files.readString(file));
        assertTrue(invalidated.isEmpty());
    }

    @Test void cancelledDeleteAndInvalidNamesCannotRemoveAnything() throws Exception {
        var file = sample();
        var job = askDelete(file.getFileName().toString());
        job.cancel();
        job.confirmDelete();
        assertTrue(worker.isEmpty());
        for (String id : List.of("../a.mp3", "minecraft:ui.click", "not.txt", "missing.mp3")) {
            askDelete(id);
            assertEquals(SoundImport.Status.ERROR, reports.getLast().status());
        }
        assertTrue(java.nio.file.Files.exists(file));
        assertEquals(0, scans.get());
    }

    @Test void everyFailureHasAnEnglishTranslation() {
        for (Reason reason : Reason.values()) {
            assertFalse(Localization.english(reason.key).isBlank(), reason.name());
        }
    }
}
