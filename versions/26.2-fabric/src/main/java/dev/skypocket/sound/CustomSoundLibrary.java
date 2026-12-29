package dev.skypocket.sound;

import dev.skypocket.SkyPocketLog;
import dev.skypocket.sound.SoundImportException.Reason;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Local directory and bounded source reads. Dialogs never occupy playback workers. */
public final class CustomSoundLibrary {
    private static final SkyPocketLog LOGGER = SkyPocketLog.of("sound");
    static final ExecutorService IMPORT = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().name("skypocket-sound-import").daemon().factory());

    private CustomSoundLibrary() {}

    static void init() {
        try {
            Files.createDirectories(soundDir());
        } catch (IOException e) {
            LOGGER.warn("Failed to create sound folder", e);
        }
    }

    static Path soundDir() {
        return FabricLoader.getInstance().getGameDir().resolve("skypocket").resolve("sound");
    }

    static CompletableFuture<List<String>> scanAsync() {
        return CompletableFuture.supplyAsync(CustomSoundLibrary::scan, IMPORT);
    }

    private static List<String> scan() {
        Path dir = soundDir();
        if (Files.isSymbolicLink(dir)) throw new IllegalStateException("Linked sound directory");
        SoundManager.pruneChanged(dir);
        try (var paths = Files.list(dir)) {
            return paths.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                    .map(path -> path.getFileName().toString()).filter(SoundRequest::isFileName)
                    .sorted(String.CASE_INSENSITIVE_ORDER).toList();
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    static byte[] readSource(Path source) throws SoundImportException {
        try {
            if (Files.notExists(source, LinkOption.NOFOLLOW_LINKS)) throw new SoundImportException(Reason.MISSING);
            if (!Files.isRegularFile(source, LinkOption.NOFOLLOW_LINKS)) throw new SoundImportException(Reason.READ);
            if (Files.size(source) > PcmAudioStream.MAX_BYTES) throw new SoundImportException(Reason.SIZE);
            try (var input = Files.newInputStream(source, LinkOption.NOFOLLOW_LINKS)) {
                byte[] data = input.readNBytes(PcmAudioStream.MAX_BYTES + 1);
                if (data.length > PcmAudioStream.MAX_BYTES) throw new SoundImportException(Reason.SIZE);
                return data;
            }
        } catch (SoundImportException e) {
            throw e;
        } catch (NoSuchFileException e) {
            throw new SoundImportException(Reason.MISSING, e);
        } catch (IOException | SecurityException e) {
            throw new SoundImportException(Reason.READ, e);
        }
    }

    static void shutdown() {
        IMPORT.shutdownNow();
    }
}
