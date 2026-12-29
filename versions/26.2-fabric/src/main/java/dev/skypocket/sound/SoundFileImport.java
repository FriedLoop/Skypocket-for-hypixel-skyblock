package dev.skypocket.sound;

import dev.skypocket.sound.SoundImportException.Reason;
import dev.skypocket.util.FileName;

import java.io.IOException;
import java.nio.file.*;
import java.util.Locale;
import java.util.function.BooleanSupplier;

/** Only validated source bytes survive the confirmation dialog. No open file, PCM or worker is held. */
final class SoundFileImport {
    private final Path target;
    private final byte[] bytes;
    private final PcmCache.Stamp previous;
    private final boolean same;

    private SoundFileImport(Path target, byte[] bytes, PcmCache.Stamp previous, boolean same) {
        this.target = target;
        this.bytes = bytes;
        this.previous = previous;
        this.same = same;
    }

    String name() { return target.getFileName().toString(); }
    boolean sameFile() { return same; }
    boolean conflict() { return previous != null && !same; }

    static SoundFileImport prepare(Path directory, Path source) throws SoundImportException {
        String name = source.getFileName() == null ? "" : source.getFileName().toString();
        if (!name.toLowerCase(Locale.ROOT).endsWith(".mp3")) throw new SoundImportException(Reason.FORMAT);
        Path target = FileName.resolve(directory, name, "");
        if (target == null || !SoundRequest.isFileName(name)) throw new SoundImportException(Reason.NAME);
        byte[] bytes = CustomSoundLibrary.readSource(source);
        try {
            Path dir = target.getParent();
            Files.createDirectories(dir);
            if (Files.isSymbolicLink(dir)) throw new SoundImportException(Reason.WRITE);
            PcmCache.Stamp stamp = null;
            if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
                stamp = PcmCache.Stamp.read(target);
                // Preserve the actual spelling on case-insensitive filesystems.
                target = dir.resolve(target.toRealPath().getFileName());
                if (Files.isSameFile(source, target)) return new SoundFileImport(target, null, stamp, true);
            }
            try {
                PcmAudioStream.validate(bytes);
            } catch (SoundImportException failure) {
                throw failure;
            } catch (Exception failure) {
                throw new SoundImportException(Reason.DECODE, failure);
            }
            return new SoundFileImport(target, bytes, stamp, false);
        } catch (SoundImportException failure) {
            throw failure;
        } catch (IOException | SecurityException failure) {
            throw new SoundImportException(Reason.WRITE, failure);
        }
    }

    private Path numbered(int n) throws SoundImportException {
        String name = name();
        String suffix = " (" + n + ")" + name.substring(name.length() - 4);
        int end = Math.min(name.length() - 4, 240 - suffix.length());
        if (Character.isHighSurrogate(name.charAt(end - 1))) end--;
        Path result = FileName.resolve(target.getParent(), name.substring(0, end) + suffix, "");
        if (result == null) throw new SoundImportException(Reason.NAME);
        return result;
    }

    /** Non-atomic providers: keep a recovery copy until the new file is in place. */
    static Path replaceWithBackup(Path temp, Path target) throws IOException {
        Path backup = temp.resolveSibling(temp.getFileName() + ".bak");
        Files.move(target, backup);
        try {
            Files.move(temp, target);
        } catch (IOException | SecurityException failure) {
            try {
                Files.move(backup, target);
            } catch (IOException | SecurityException restore) {
                // Another writer may now own target. Never overwrite it during rollback.
                failure.addSuppressed(restore);
                dev.skypocket.SkyPocketLog.of("sound").warn("Original sound retained at " + backup, failure);
            }
            throw failure;
        }
        try {
            Files.deleteIfExists(backup);
        } catch (IOException | SecurityException leftover) {
            dev.skypocket.SkyPocketLog.of("sound").warn("Cannot remove old sound backup " + backup, leftover);
        }
        return target;
    }

    /** Null means the owner closed before commit. Creation never uses ATOMIC_MOVE, which may clobber. */
    Path commit(SoundImport.Choice choice, BooleanSupplier valid) throws SoundImportException {
        if (same) return target;
        if (conflict() && choice == null) throw new SoundImportException(Reason.CHANGED);
        Path dir = target.getParent();
        try {
            if (!valid.getAsBoolean()) return null;
            if (Files.isSymbolicLink(dir)) throw new SoundImportException(Reason.WRITE);
            Path temp = Files.createTempFile(dir, ".import-", ".tmp");
            try {
                Files.write(temp, bytes, LinkOption.NOFOLLOW_LINKS, StandardOpenOption.WRITE);
                if (!valid.getAsBoolean() || Thread.currentThread().isInterrupted()) return null;
                if (Files.isSymbolicLink(dir)) throw new SoundImportException(Reason.WRITE);
                if (conflict() && choice == SoundImport.Choice.REPLACE) {
                    if (!previous.equals(PcmCache.Stamp.read(target))) throw new SoundImportException(Reason.CHANGED);
                    try {
                        return Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                    } catch (AtomicMoveNotSupportedException unsupported) {
                        return replaceWithBackup(temp, target);
                    }
                }
                if (!conflict()) return Files.move(temp, target);
                for (int n = 2; n <= 10000 && valid.getAsBoolean(); n++) {
                    try {
                        return Files.move(temp, numbered(n));
                    } catch (FileAlreadyExistsException taken) {
                        // Retry without ever requesting replacement.
                    }
                }
                throw new SoundImportException(Reason.WRITE);
            } finally {
                Files.deleteIfExists(temp);
            }
        } catch (SoundImportException failure) {
            throw failure;
        } catch (FileAlreadyExistsException | NoSuchFileException changed) {
            throw new SoundImportException(Reason.CHANGED, changed);
        } catch (IOException | SecurityException failure) {
            throw new SoundImportException(Reason.WRITE, failure);
        }
    }
}
