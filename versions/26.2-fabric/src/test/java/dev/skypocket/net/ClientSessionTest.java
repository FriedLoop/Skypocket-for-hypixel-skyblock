package dev.skypocket.net;

import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ClientSessionTest {

    @Test
    void resetAllInvokesEveryHolderAndIsolatesFailures() {
        AtomicInteger before = new AtomicInteger();
        AtomicInteger after = new AtomicInteger();
        ClientSession.register(before::incrementAndGet);
        ClientSession.register(() -> {
            throw new IllegalStateException("broken tracker");
        });
        ClientSession.register(after::incrementAndGet);

        ClientSession.resetAll("test");

        assertEquals(1, before.get());
        assertEquals(1, after.get());
    }

    @Test
    void duplicateRegistrationIsIgnored() {
        AtomicInteger calls = new AtomicInteger();
        ClientSession.SessionScoped holder = calls::incrementAndGet;

        ClientSession.register(holder);
        ClientSession.register(holder);
        ClientSession.resetAll("test");

        assertEquals(1, calls.get());
    }

    @Test
    void registeredCountReflectsTheWiring() {
        int before = ClientSession.registeredCount();
        Object marker = new Object();
        ClientSession.register(() -> marker.toString());
        assertEquals(before + 1, ClientSession.registeredCount());
        assertTrue(ClientSession.registeredCount() >= 1);
    }
}
