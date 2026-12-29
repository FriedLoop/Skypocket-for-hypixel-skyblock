package dev.skypocket.sound;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Consumer;
import java.util.function.Function;

/** Client-thread admission control. Playback can join a running cache job, so never cancel it on a setting edit. */
final class SoundWarmup {
    private final Function<String, CompletableFuture<Void>> submit;
    private final Set<String> waiting = new LinkedHashSet<>();
    private Set<String> configured = Set.of();
    private String active;

    record Result(int ready, int failed, int skipped) {}
    private Set<String> requested;
    private Consumer<Result> report;
    private int ready, failed, skipped;
    private CompletableFuture<Void> task;

    SoundWarmup(Function<String, CompletableFuture<Void>> submit) {
        this.submit = submit;
    }

    // Only an explicit command asks for a report. Repeating it replaces the previous observation.
    void observe(Consumer<Result> listener) {
        requested = new LinkedHashSet<>(configured);
        report = listener;
        ready = failed = skipped = 0;
    }

    void update(Set<String> files, boolean force) {
        if (report != null) {
            int before = requested.size();
            requested.retainAll(files);
            skipped += before - requested.size();
        }
        waiting.retainAll(files);
        for (String name : files) {
            if ((force || !configured.contains(name)) && (!name.equals(active) || task.isDone())) waiting.add(name);
        }
        configured = Set.copyOf(files);
    }

    void tick(boolean busy) {
        if (task != null) {
            if (!task.isDone()) return;
            // Only executor saturation is transient. Do not retry missing or damaged files every tick.
            if (task.isCompletedExceptionally() && !task.isCancelled()
                    && task.exceptionNow() instanceof RejectedExecutionException && configured.contains(active)) {
                waiting.add(active);
            } else if (report != null && !waiting.contains(active) && requested.remove(active)) {
                if (task.isCompletedExceptionally()) failed++;
                else ready++;
            }
            active = null;
            task = null;
        }
        if (report != null && requested.isEmpty()) {
            var listener = report;
            report = null;
            listener.accept(new Result(ready, failed, skipped));
        }
        if (busy || waiting.isEmpty()) return;
        active = waiting.iterator().next();
        waiting.remove(active);
        task = submit.apply(active);
    }

    boolean reporting() { return report != null; }
    int configuredCount() { return configured.size(); }

    int remaining() { return waiting.size() + (task == null ? 0 : 1); }

    // The owning cache cancels the actual work. A stale completion cannot enqueue anything here.
    void clear() {
        report = null;
        requested = null;
        waiting.clear();
        active = null;
        task = null;
    }
}
