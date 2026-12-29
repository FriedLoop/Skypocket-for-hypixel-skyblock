package dev.skypocket.sound;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class SoundCatalogTest {
    @Test void pollsNeverRescanAndObsoleteCompletionsCannotOverwriteImportOrReload() {
        var events = new AtomicInteger();
        var requests = new java.util.ArrayList<CompletableFuture<List<String>>>();
        var catalog = new SoundCatalog(() -> List.of("test:" + events.incrementAndGet()), () -> {
            var scan = new CompletableFuture<List<String>>();
            requests.add(scan);
            return scan;
        });
        var first = catalog.snapshot();
        assertTrue(first.loading());
        catalog.refresh();
        assertSame(first, catalog.snapshot());
        assertEquals(1, requests.size());
        catalog.imported();
        requests.get(1).complete(List.of("fresh.mp3"));
        requests.getFirst().complete(List.of("old.mp3"));
        var next = catalog.snapshot();
        assertEquals(List.of("fresh.mp3"), next.files());
        assertSame(first.events(), next.events());
        assertThrows(UnsupportedOperationException.class, () -> next.files().clear());
        catalog.refresh();
        catalog.invalidateEvents();
        assertEquals(List.of("test:2"), catalog.snapshot().events());
        requests.get(2).complete(List.of("late.mp3"));
        assertTrue(catalog.snapshot().loading());
        requests.get(3).complete(List.of());
        assertEquals(List.of(), catalog.snapshot().files());
        assertFalse(catalog.snapshot().loading());
    }

    @Test void directoryErrorsDoNotHideNativeEventsAndRetryCanRecover() {
        var calls = new AtomicInteger();
        var catalog = new SoundCatalog(() -> List.of("test:event"), () -> switch (calls.incrementAndGet()) {
            case 1 -> throw new RejectedExecutionException();
            case 2 -> CompletableFuture.failedFuture(new IllegalStateException());
            default -> CompletableFuture.completedFuture(List.of("ok.mp3"));
        });
        assertTrue(catalog.snapshot().failed());
        assertEquals(1, catalog.snapshot().events().size());
        catalog.refresh();
        assertTrue(catalog.snapshot().failed());
        catalog.refresh();
        assertFalse(catalog.snapshot().failed());
        assertEquals("ok.mp3", catalog.snapshot().files().getFirst());
    }
}
