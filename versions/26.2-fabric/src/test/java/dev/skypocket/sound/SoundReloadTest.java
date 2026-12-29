package dev.skypocket.sound;

import net.minecraft.server.packs.resources.PreparableReloadListener;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class SoundReloadTest {
    @Test void staleRequestsAreInvalidBeforeClientCleanupAndEachApplyCountsOnce() {
        AtomicInteger clears = new AtomicInteger();
        SoundReload listener = new SoundReload(clears::incrementAndGet);
        ArrayDeque<Runnable> client = new ArrayDeque<>();
        for (int i = 0; i < 3; i++) {
            int old = listener.epoch();
            var ready = new CompletableFuture<Void>();
            var reload = listener.reload(null, Runnable::run, new PreparableReloadListener.PreparationBarrier() {
                @Override public <T> CompletableFuture<T> wait(T value) {
                    return ready.thenApply(ignored -> value);
                }
            }, client::add);
            assertNotEquals(old, listener.epoch());
            assertTrue(client.isEmpty());
            ready.complete(null);
            assertFalse(reload.isDone());
            assertEquals(i, clears.get());
            assertEquals(i, listener.completed());
            client.remove().run();
            reload.join();
            assertEquals(i + 1, clears.get());
            assertEquals(i + 1, listener.completed());
        }
    }
}
