package dev.skypocket.update;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static dev.skypocket.update.UpdateServiceTest.START;
import static org.junit.jupiter.api.Assertions.*;

class ManifestSourceTest {
    private final UpdateServiceTest.TestClock clock = new UpdateServiceTest.TestClock();
    private HttpServer server;
    private ManifestSource source;

    @BeforeEach void open() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
        source = new ManifestSource(server.getAddress().getPort());
    }

    @AfterEach void close() { server.stop(0); }

    @Test void conditionalGetAndNoPlayerIdentifiers() throws Exception {
        String json = UpdateServiceTest.sample();
        AtomicInteger count = new AtomicInteger();
        server.createContext("/updates.json", exchange -> {
            try (exchange) {
                if (!exchange.getRequestURI().toString().equals("/updates.json")
                        || !exchange.getRequestMethod().equals("GET")
                        || exchange.getRequestHeaders().containsKey("Authorization")
                        || exchange.getRequestHeaders().containsKey("Cookie")) {
                    exchange.sendResponseHeaders(400, -1);
                    return;
                }
                count.incrementAndGet();
                if ("\"seven\"".equals(exchange.getRequestHeaders().getFirst("If-None-Match"))) {
                    exchange.sendResponseHeaders(304, -1);
                } else {
                    exchange.getResponseHeaders().add("ETag", "\"seven\"");
                    exchange.sendResponseHeaders(200, 0);
                    exchange.getResponseBody().write(json.getBytes(StandardCharsets.UTF_8));
                }
            }
        });
        var first = source.fetch(null, clock);
        assertEquals(json, first.body());
        assertEquals(304, source.fetch(first.etag(), clock).status());
        assertEquals(2, count.get());
    }

    @Test void noRedirectsAndRetryAfter() throws Exception {
        server.createContext("/updates.json", exchange -> {
            try (exchange) {
                exchange.getResponseHeaders().add("Location", "/other");
                exchange.getResponseHeaders().add("Retry-After", "3600");
                exchange.sendResponseHeaders(302, -1);
            }
        });
        var response = source.fetch(null, clock);
        assertEquals(302, response.status());
        assertEquals(START.plusSeconds(3600), response.retryAfter());
        assertEquals(START, ManifestSource.retryAt("Fri, 1 Jan 2027 00:00:00 GMT", START));
        assertNull(ManifestSource.retryAt("not-a-date", START));
    }

    @Test void closeDelimitedEmpty429KeepsRetryAfterOnEveryRequest() throws Exception {
        // HttpServer adds Content-Length or chunk framing. Reproduce the original HTTP/1.0 wire format.
        try (var worker = Executors.newVirtualThreadPerTaskExecutor();
             var listener = new ServerSocket(0, 10, InetAddress.getByName("127.0.0.1"))) {
            listener.setSoTimeout(5000);
            var transport = new ManifestSource(listener.getLocalPort());
            int attempts = 50;
            var serving = worker.submit(() -> {
                for (int i = 0; i < attempts; i++) {
                    try (var socket = listener.accept()) {
                        socket.setSoTimeout(5000);
                        var request = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
                        String line;
                        while ((line = request.readLine()) != null && !line.isEmpty()) { /* consume request */ }
                        socket.getOutputStream().write(("HTTP/1.0 429 Too Many Requests\r\n"
                                + "Retry-After: 20\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                        // Separate header delivery from EOF as in the Python preview server.
                        Thread.sleep(1);
                        socket.shutdownOutput();
                    }
                }
                return null;
            });
            for (int i = 0; i < attempts; i++) {
                var response = transport.fetch("\"previous\"", clock);
                assertEquals(429, response.status());
                assertEquals(START.plusSeconds(20), response.retryAfter());
                assertNull(response.body());
            }
            serving.get(5, TimeUnit.SECONDS);
        }
    }

    @Test void slow429DoesNotWaitForTheErrorBody() throws Exception {
        var release = new CountDownLatch(1);
        server.createContext("/updates.json", exchange -> {
            try (exchange) {
                exchange.getResponseHeaders().add("Retry-After", "20");
                exchange.sendResponseHeaders(429, 16);
                exchange.getResponseBody().flush(); // Send headers now, withhold the body.
                release.await(8, TimeUnit.SECONDS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        });
        try {
            var response = source.fetch(null, clock);
            assertEquals(429, response.status());
            assertEquals(START.plusSeconds(20), response.retryAfter());
            assertNull(response.body());
        } finally {
            release.countDown();
        }
    }

    @Test void repeatedEmpty429BlocksEarlyRetriesThenRecovers(@TempDir java.nio.file.Path folder) throws Exception {
        var calls = new AtomicInteger();
        var data = UpdateServiceTest.sample().getBytes(StandardCharsets.UTF_8);
        server.createContext("/updates.json", exchange -> {
            try (exchange) {
                if (calls.incrementAndGet() <= 2) {
                    exchange.getResponseHeaders().add("Retry-After", "20");
                    exchange.sendResponseHeaders(429, -1);
                } else {
                    exchange.sendResponseHeaders(200, data.length);
                    exchange.getResponseBody().write(data);
                }
            }
        });
        var callbacks = new LinkedBlockingQueue<Runnable>();
        var env = new UpdateResolver.Environment(UpdateVersion.parse("0.6.0"), "26.3", UpdateVersion.parse("0.20.0"), 25);
        var prefs = new UpdateResolver.Preferences(UpdateVersion.Channel.BETA, UpdateResolver.Platform.AUTO, null);
        var path = folder.resolve("updates.json");
        try (var service = new UpdateService(callbacks::add, source, path, clock, env, prefs, false)) {
            deliver(callbacks);
            for (int attempt = 1; attempt <= 2; attempt++) {
                assertTrue(service.checkNow());
                deliver(callbacks);
                assertEquals(UpdateState.Failure.RATE_LIMIT, service.state().failure());
                var deadline = clock.time.plusSeconds(20);
                assertEquals(deadline, service.manualDeadline());
                assertEquals(deadline, UpdateCache.read(path, clock.time).retryAfter());
                clock.time = clock.time.plusSeconds(10);
                assertFalse(service.checkNow());
                clock.time = deadline.minusNanos(1);
                assertFalse(service.checkNow());
                assertEquals(attempt, calls.get());
                clock.time = deadline;
            }
            assertTrue(service.checkNow());
            deliver(callbacks);
            assertTrue(service.state().available());
            assertEquals(clock.time.plusSeconds(10), service.manualDeadline());
            assertNull(UpdateCache.read(path, clock.time).retryAfter());
            assertEquals(3, calls.get());
        }
    }

    private static void deliver(LinkedBlockingQueue<Runnable> callbacks) throws InterruptedException {
        var callback = callbacks.poll(5, TimeUnit.SECONDS);
        assertNotNull(callback);
        callback.run();
    }

    @Test void compressedErrorPreservesStatusAndThrottle() throws Exception {
        server.createContext("/updates.json", exchange -> {
            try (exchange) {
                clock.time = START.plusSeconds(2);
                exchange.getResponseHeaders().add("Content-Encoding", "gzip");
                exchange.getResponseHeaders().add("Retry-After", "7200");
                exchange.sendResponseHeaders(429, 0);
                exchange.getResponseBody().write(new byte[UpdateManifest.MAX_BYTES + 1]);
            } catch (java.io.IOException disconnected) {
                // Client needs only the error headers.
            }
        });
        var response = source.fetch(null, clock);
        assertEquals(429, response.status());
        assertEquals(START.plusSeconds(7202), response.retryAfter());
        assertNull(response.body());
    }

    @Test void retryAfterDatesAreAbsoluteAndUnreasonableValuesAreBounded() {
        var limit = START.plus(java.time.Duration.ofDays(30));
        assertEquals(START.plusSeconds(60), ManifestSource.retryAt("Fri, 1 Jan 2027 00:01:00 GMT", START.plusSeconds(5)));
        assertNull(ManifestSource.retryAt("Fri, 1 Jan 2027 00:01:00 GMT", START.plusSeconds(61)));
        assertEquals(limit, ManifestSource.retryAt("9".repeat(100), START));
        assertEquals(limit, ManifestSource.retryAt("1 Jan 2099 00:00:00 GMT", START));
        assertEquals(START.plusSeconds(42), ManifestSource.retryAt("000042", START));
    }

    @Test void stillRejectsEncodedSuccess() {
        server.createContext("/updates.json", exchange -> {
            try (exchange) {
                exchange.getResponseHeaders().add("Content-Encoding", "gzip");
                exchange.sendResponseHeaders(200, -1);
            }
        });
        assertThrows(java.io.IOException.class, () -> source.fetch(null, clock));
    }

    @Test void servicePersistsAndReusesLoopbackManifest(@TempDir java.nio.file.Path folder) throws Exception {
        byte[] data = UpdateServiceTest.sample().getBytes(StandardCharsets.UTF_8);
        var count = new AtomicInteger();
        server.createContext("/updates.json", exchange -> {
            try (exchange) {
                count.incrementAndGet();
                exchange.sendResponseHeaders(200, data.length);
                exchange.getResponseBody().write(data);
            }
        });
        var callbacks = new LinkedBlockingQueue<Runnable>();
        var env = new UpdateResolver.Environment(UpdateVersion.parse("0.6.0"), "26.3", UpdateVersion.parse("0.20.0"), 25);
        var prefs = new UpdateResolver.Preferences(UpdateVersion.Channel.STABLE, UpdateResolver.Platform.AUTO, null);
        var clock = java.time.Clock.fixed(START, java.time.ZoneOffset.UTC);
        for (int launch = 0; launch < 2; launch++) {
            try (var service = new UpdateService(callbacks::add, source, folder.resolve("updates.json"), clock, env, prefs, true)) {
                deliver(callbacks);
                if (launch == 0) deliver(callbacks);
                assertTrue(service.state().available());
                assertEquals(UpdateResolver.Platform.CURSEFORGE, service.state().result().destination());
                var notices = new java.util.ArrayList<UpdateNotifications.Notice>();
                var session = new UpdateNotifications(folder.resolve("update-state.json"), env.minecraft(),
                        env.installed(), true, Runnable::run, e -> fail(e));
                session.deliver(service.state(), false, true, true, notices::add);
                assertTrue(notices.isEmpty());
                session.deliver(service.state(), true, true, true, notices::add);
                session.deliver(service.state(), true, true, true, notices::add);
                assertEquals(1, notices.size());
                assertEquals(UpdateVersion.parse("0.6.1"), notices.getFirst().available());
                assertFalse(notices.getFirst().upgraded());
            }
        }
        assertEquals(1, count.get());
    }

    @Test void rejectOversizeChunkedBody() {
        server.createContext("/updates.json", exchange -> {
            try (exchange) {
                exchange.sendResponseHeaders(200, 0);
                exchange.getResponseBody().write(new byte[UpdateManifest.MAX_BYTES + 1]);
            }
        });
        assertThrows(java.util.concurrent.ExecutionException.class, () -> source.fetch(null, clock));
    }

    @Test void timeoutIncludesBodyAfterHeaders() {
        CountDownLatch release = new CountDownLatch(1);
        server.createContext("/updates.json", exchange -> {
            try (exchange) {
                exchange.sendResponseHeaders(200, 0);
                exchange.getResponseBody().flush();
                release.await(8, TimeUnit.SECONDS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        });
        try {
            Exception ex = assertThrows(Exception.class, () -> source.fetch(null, clock));
            assertTrue(ex instanceof java.util.concurrent.TimeoutException
                    || ex.getCause() instanceof java.net.http.HttpTimeoutException, ex.toString());
        } finally {
            release.countDown();
        }
    }
}
