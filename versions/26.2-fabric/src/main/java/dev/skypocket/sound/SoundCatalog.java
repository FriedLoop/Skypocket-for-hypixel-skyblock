package dev.skypocket.sound;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Supplier;

/** Client-thread snapshot. Only the directory walk runs on the import worker. */
public final class SoundCatalog {
    public static final SoundCatalog INSTANCE = new SoundCatalog(SoundManager::listEvents, CustomSoundLibrary::scanAsync);
    public record Snapshot(List<String> events, List<String> files, boolean loading, boolean failed) {}

    private final Supplier<List<String>> events;
    private final Supplier<CompletableFuture<List<String>>> scanner;
    private Snapshot current;
    private CompletableFuture<List<String>> pending;

    SoundCatalog(Supplier<List<String>> events, Supplier<CompletableFuture<List<String>>> scanner) {
        this.events = events;
        this.scanner = scanner;
    }

    void invalidateEvents() {
        current = null;
        pending = null;
    }

    void imported() {
        // An older scan may have enumerated the folder before the move completed.
        pending = null;
        refresh();
    }

    public void refresh() {
        SoundManager.retryFeedback();
        if (pending != null && !pending.isDone()) return;
        var ids = current == null ? List.copyOf(events.get()) : current.events();
        current = new Snapshot(ids, current == null ? List.of() : current.files(), true, false);
        try {
            pending = scanner.get();
        } catch (RejectedExecutionException unavailable) {
            pending = CompletableFuture.failedFuture(unavailable);
        }
    }

    public Snapshot snapshot() {
        if (current == null) refresh();
        if (pending != null && pending.isDone()) {
            try {
                current = new Snapshot(current.events(), List.copyOf(pending.join()), false, false);
            } catch (CompletionException | java.util.concurrent.CancellationException failure) {
                current = new Snapshot(current.events(), List.of(), false, true);
            }
            pending = null;
        }
        return current;
    }
}
