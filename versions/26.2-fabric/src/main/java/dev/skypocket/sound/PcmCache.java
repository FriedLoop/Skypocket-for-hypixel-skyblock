package dev.skypocket.sound;

import dev.skypocket.sound.PcmAudioStream.Clip;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileTime;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;

/** File reads and decodes run outside the monitor. Subscribers never own the shared job. */
final class PcmCache {
    static final int MAX_BYTES = 16 * 1024 * 1024;
    static final int MAX_ENTRIES = 32;

    @FunctionalInterface
    interface Decoder { Clip decode(Path file) throws Exception; }

    record Stamp(long size, FileTime modified, FileTime created, Object key) {
        static Stamp read(Path file) throws IOException {
            var a = Files.readAttributes(file, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
            if (!a.isRegularFile()) throw new IOException("Missing or linked MP3");
            return new Stamp(a.size(), a.lastModifiedTime(), a.creationTime(), a.fileKey());
        }
    }

    private record Entry(Stamp stamp, Clip clip) {}

    private static final class Job {
        final CompletableFuture<Clip> result = new CompletableFuture<>();
        Future<?> task;

        void cancel() {
            task.cancel(true);
            result.cancel(false);
        }
    }

    record Stats(int entries, long bytes, int pending, long decodes, long hits, long joined,
                 long evictions, long failed, long rejected) {}

    private final ExecutorService worker;
    private final Decoder decoder;
    private final int maxEntries;
    private final long maxBytes;
    private final Map<Path, Job> pending = new HashMap<>();
    private final LinkedHashMap<Path, Entry> entries = new LinkedHashMap<>(16, 0.75f, true);
    private long bytes, decodes, hits, joined, evictions, failed, rejected;

    PcmCache(ExecutorService worker) {
        this(worker, PcmAudioStream::decodeClip, MAX_ENTRIES, MAX_BYTES);
    }

    PcmCache(ExecutorService worker, Decoder decoder, int maxEntries, long maxBytes) {
        this.worker = worker;
        this.decoder = decoder;
        this.maxEntries = maxEntries;
        this.maxBytes = maxBytes;
    }

    synchronized Stats stats() {
        return new Stats(entries.size(), bytes, pending.size(), decodes, hits, joined, evictions, failed, rejected);
    }

    CompletableFuture<PcmAudioStream> open(Path file) {
        return load(file).thenApply(Clip::open);
    }

    CompletableFuture<Void> warm(Path file) {
        return load(file).thenAccept(ignored -> {});
    }

    private synchronized CompletableFuture<Clip> load(Path path) {
        Path file = path.toAbsolutePath().normalize();
        Job running = pending.get(file);
        if (running != null) {
            joined++;
            return running.result;
        }
        Job job = new Job();
        pending.put(file, job);
        try {
            job.task = worker.submit(() -> prepare(file, job));
        } catch (RejectedExecutionException busy) {
            pending.remove(file);
            rejected++;
            job.result.completeExceptionally(busy);
        }
        return job.result;
    }

    private void prepare(Path file, Job job) {
        try {
            Stamp stamp = Stamp.read(file);
            Clip clip = null;
            synchronized (this) {
                if (pending.get(file) != job) return;
                Entry entry = entries.get(file);
                if (entry != null && stamp.equals(entry.stamp)) {
                    hits++;
                    clip = entry.clip;
                } else {
                    remove(file);
                    decodes++;
                }
            }
            if (clip == null) {
                clip = decoder.decode(file);
                if (!stamp.equals(Stamp.read(file))) throw new IOException("MP3 changed during decode");
            }
            synchronized (this) {
                if (!pending.remove(file, job)) return;
                if (!entries.containsKey(file) && clip.bytes() <= maxBytes && maxEntries > 0) {
                    entries.put(file, new Entry(stamp, clip));
                    bytes += clip.bytes();
                    while (entries.size() > maxEntries || bytes > maxBytes) {
                        bytes -= entries.pollFirstEntry().getValue().clip.bytes();
                        evictions++;
                    }
                }
            }
            job.result.complete(clip);
        } catch (Exception error) {
            synchronized (this) {
                if (!pending.remove(file, job)) return;
                remove(file);
                failed++;
            }
            job.result.completeExceptionally(error);
        }
    }

    private void remove(Path file) {
        Entry old = entries.remove(file);
        if (old != null) bytes -= old.clip.bytes();
    }

    /** Called on the directory worker. Do not hold the LRU lock over filesystem I/O. */
    void pruneChanged(Path directory) {
        Path dir = directory.toAbsolutePath().normalize();
        Map<Path, Entry> saved;
        synchronized (this) { saved = Map.copyOf(entries); }
        saved.forEach((path, entry) -> {
            if (!dir.equals(path.getParent())) return;
            try {
                if (entry.stamp.equals(Stamp.read(path))) return;
            } catch (IOException ignored) {
                // Removed, unreadable or replaced with a non-regular file.
            }
            synchronized (this) {
                if (entries.get(path) == entry) remove(path);
            }
        });
    }

    void invalidate(Path path) {
        Path file = path.toAbsolutePath().normalize();
        Job job;
        synchronized (this) {
            remove(file);
            job = pending.remove(file);
        }
        if (job != null) job.cancel();
    }

    /** Counts detached cache entries, not heap freed: active streams can still own the samples. */
    record Reset(int entries, long bytes, int pending) {}

    Reset reset(boolean discardClips) {
        Reset removed;
        List<Job> cancelled;
        synchronized (this) {
            removed = new Reset(discardClips ? entries.size() : 0, discardClips ? bytes : 0, pending.size());
            cancelled = List.copyOf(pending.values());
            pending.clear();
            if (discardClips) {
                entries.clear();
                bytes = 0;
            }
        }
        cancelled.forEach(Job::cancel);
        return removed;
    }
}
