package dev.skypocket.sound;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.skypocket.sound.SoundImportException.Reason;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class CustomSoundLibraryTest {
    @TempDir Path root;

    @Test void validatedReplacementPreservesOldCopyOnDecodeFailure() throws Exception {
        Path dir = root.resolve("sound");
        Path source = root.resolve("提示.MP3");
        Path target = dir.resolve(source.getFileName());
        for (int ch : new int[]{1, 2}) {
            try (var in = getClass().getResourceAsStream("/sound/test" + ch + ".mp3")) {
                assertNotNull(in);
                Files.write(source, in.readAllBytes());
            }
            var prepared = SoundFileImport.prepare(dir, source);
            prepared.commit(prepared.conflict() ? SoundImport.Choice.REPLACE : null, () -> true);
            byte[] saved = Files.readAllBytes(target);
            assertArrayEquals(Files.readAllBytes(source), saved);
            Files.write(source, new byte[0]);
            assertFailure(Reason.DECODE, dir, source);
            assertArrayEquals(saved, Files.readAllBytes(target));
            try (var contents = Files.list(dir)) {
                assertEquals(1, contents.count());
            }
        }
    }

    @Test void rejectsOtherExtensionsBeforeCopying() throws Exception {
        Path source = Files.writeString(root.resolve("other.txt"), "not a sound");
        assertFailure(Reason.FORMAT, root.resolve("sound"), source);
        assertFalse(Files.exists(root.resolve("sound")));
    }

    @Test void distinguishesFileErrorsAndUnwritableTarget() throws Exception {
        Path dir = root.resolve("sound");
        assertFailure(Reason.MISSING, dir, root.resolve("missing.mp3"));
        assertFailure(Reason.NAME, dir, root.resolve("bad..name.mp3"));
        assertFailure(Reason.READ, dir, Files.createDirectory(root.resolve("folder.mp3")));
        Path large = root.resolve("large.mp3");
        try (var out = new java.io.RandomAccessFile(large.toFile(), "rw")) {
            out.setLength(PcmAudioStream.MAX_BYTES + 1L);
        }
        assertFailure(Reason.SIZE, dir, large);
        Files.writeString(dir, "not a directory");
        assertFailure(Reason.WRITE, dir, Files.writeString(root.resolve("a.mp3"), "test"));
    }

    private Path source() throws Exception {
        Path file = root.resolve("通知.MP3");
        try (var in = getClass().getResourceAsStream("/sound/test1.mp3")) {
            Files.copy(in, file);
        }
        return file;
    }

    @Test void collisionWithoutChoiceCannotReplace() throws Exception {
        Path file = source();
        Path dir = Files.createDirectory(root.resolve("sounds"));
        Path existing = Files.writeString(dir.resolve(file.getFileName()), "original");
        var pending = SoundFileImport.prepare(dir, file);
        assertTrue(pending.conflict());
        assertThrows(SoundImportException.class, () -> pending.commit(null, () -> true));
        assertEquals("original", Files.readString(existing));
    }

    @Test void keepBothSkipsExistingNumbersWithoutChangingOriginal() throws Exception {
        Path file = source();
        Path dir = Files.createDirectory(root.resolve("sounds"));
        Path old = Files.writeString(dir.resolve(file.getFileName()), "old");
        Files.writeString(dir.resolve("通知 (2).MP3"), "two");
        for (int i = 3; i <= 4; i++) {
            var pending = SoundFileImport.prepare(dir, file);
            Path copy = pending.commit(SoundImport.Choice.KEEP_BOTH, () -> true);
            assertEquals("通知 (" + i + ").MP3", copy.getFileName().toString());
            assertEquals(-1L, Files.mismatch(file, copy));
        }
        assertEquals("old", Files.readString(old));
        assertEquals("two", Files.readString(dir.resolve("通知 (2).MP3")));
    }

    @Test void sameSourceIsNotReplaced() throws Exception {
        Path file = source();
        var pending = SoundFileImport.prepare(root, file);
        assertTrue(pending.sameFile());
        assertFalse(pending.conflict());
        assertEquals(file, pending.commit(null, () -> true));
    }

    @Test void sourceChangeAfterValidationCannotInjectNewBytes() throws Exception {
        Path file = source();
        Path dir = root.resolve("sounds");
        byte[] valid = Files.readAllBytes(file);
        var pending = SoundFileImport.prepare(dir, file);
        Files.writeString(file, "broken");
        assertArrayEquals(valid, Files.readAllBytes(pending.commit(null, () -> true)));
    }

    @Test void newFileAfterPreparationIsNeverOverwritten() throws Exception {
        Path file = source();
        Path dir = root.resolve("sounds");
        var pending = SoundFileImport.prepare(dir, file);
        Path old = Files.writeString(dir.resolve(file.getFileName()), "unexpected");
        assertEquals(Reason.CHANGED, assertThrows(SoundImportException.class,
                () -> pending.commit(null, () -> true)).reason);
        assertEquals("unexpected", Files.readString(old));
    }

    @Test void replacementRefusesStaleConsent() throws Exception {
        Path file = source();
        Path dir = Files.createDirectory(root.resolve("sounds"));
        Path old = Files.writeString(dir.resolve(file.getFileName()), "old");
        var pending = SoundFileImport.prepare(dir, file);
        Files.writeString(old, "other content");
        assertEquals(Reason.CHANGED, assertThrows(SoundImportException.class,
                () -> pending.commit(SoundImport.Choice.REPLACE, () -> true)).reason);
        assertEquals("other content", Files.readString(old));
    }

    @Test void cancellationBeforeMoveCleansTempFile() throws Exception {
        Path dir = root.resolve("sounds");
        var pending = SoundFileImport.prepare(dir, source());
        var calls = new java.util.concurrent.atomic.AtomicInteger();
        assertNull(pending.commit(null, () -> calls.incrementAndGet() == 1));
        try (var stream = Files.list(dir)) { assertEquals(0, stream.count()); }
    }

    @Test void nonAtomicProviderCanRollbackFailedReplacement() throws Exception {
        Path target = Files.writeString(root.resolve("old.mp3"), "old");
        Path missing = root.resolve("missing.tmp");
        assertThrows(java.io.IOException.class, () -> SoundFileImport.replaceWithBackup(missing, target));
        assertEquals("old", Files.readString(target));
        try (var paths = Files.list(root)) { assertEquals(1, paths.count()); }
    }

    @Test void nonAtomicProviderDropsBackupAfterSuccess() throws Exception {
        Path target = Files.writeString(root.resolve("old.mp3"), "old");
        Path temp = Files.writeString(root.resolve("new.tmp"), "new");
        SoundFileImport.replaceWithBackup(temp, target);
        assertEquals("new", Files.readString(target));
        try (var paths = Files.list(root)) { assertEquals(1, paths.count()); }
    }

    @Test void existingTargetDirectoryRejected() throws Exception {
        Path file = source();
        var dir = Files.createDirectory(root.resolve("sounds"));
        Files.createDirectory(dir.resolve(file.getFileName()));
        assertFailure(Reason.WRITE, dir, file);
    }

    private static void assertFailure(Reason reason, Path dir, Path file) {
        var error = assertThrows(SoundImportException.class, () -> SoundFileImport.prepare(dir, file));
        assertEquals(reason, error.reason);
    }
}
