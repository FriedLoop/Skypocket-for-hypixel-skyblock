package dev.skypocket.sound;

import net.minecraft.server.packs.resources.PreparableReloadListener;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;

/** Invalidate queued completions at preparation, touch Minecraft only during client apply. */
final class SoundReload implements PreparableReloadListener {
    private final AtomicInteger epoch = new AtomicInteger();
    private final Runnable clear;
    private int completed;

    SoundReload(Runnable clear) {
        this.clear = clear;
    }

    int epoch() { return epoch.get(); }
    int completed() { return completed; }

    @Override
    public CompletableFuture<Void> reload(SharedState shared, Executor prepare,
                                          PreparationBarrier barrier, Executor apply) {
        epoch.incrementAndGet();
        return barrier.wait(null).thenRunAsync(() -> {
            clear.run();
            completed++;
        }, apply);
    }
}
