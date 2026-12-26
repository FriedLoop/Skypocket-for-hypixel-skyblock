package dev.skypocket.update;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static dev.skypocket.update.UpdateResolver.*;
import static dev.skypocket.update.UpdateResolver.Platform.*;
import static dev.skypocket.update.UpdateState.Phase.*;
import static dev.skypocket.update.UpdateVersion.parse;
import static org.junit.jupiter.api.Assertions.*;

class UpdateServiceTest {
    static final Instant START = Instant.parse("2027-01-01T00:00:00Z");
    private static final Environment ENV = new Environment(parse("0.6.0"), "26.2", parse("0.19.3"), 25);
    private static final Preferences AUTO_PREF = prefs(AUTO);
    private final BlockingQueue<Runnable> client = new LinkedBlockingQueue<>();
    private final AtomicInteger calls = new AtomicInteger();
    private UpdateService service;
    @TempDir Path dir;

    static String sample() throws IOException {
        try (var stream = UpdateServiceTest.class.getResourceAsStream("/update-fixture.json")) {
            return new String(java.util.Objects.requireNonNull(stream).readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static Preferences prefs(Platform platform) {
        return new Preferences(UpdateVersion.Channel.STABLE, platform, null);
    }

    private Path file() { return dir.resolve("cache/updates.json"); }
    private static UpdateSource.Response ok() throws IOException {
        return new UpdateSource.Response(200, sample(), "\"v7\"", null);
    }

    private void start(Instant now, boolean enabled, UpdateSource source) {
        start(Clock.fixed(now, ZoneOffset.UTC), ENV, AUTO_PREF, enabled, source);
    }

    private void start(Clock clock, Environment environment, Preferences preferences, boolean enabled, UpdateSource source) {
        if (service != null) service.close();
        service = new UpdateService(client::add, (tag, time) -> {
            calls.incrementAndGet();
            return source.fetch(tag, time);
        }, file(), clock, environment, preferences, enabled);
    }

    static final class TestClock extends Clock {
        volatile Instant time = START;
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return Clock.fixed(time, zone); }
        @Override public Instant instant() { return time; }
    }

    @Test void manualSuccessExpiresWithoutNetworkingAndHistoryAlsoExpires() throws Exception {
        var clock = new TestClock();
        start(clock, ENV, prefs(GITHUB), false, (tag, now) -> ok());
        deliver();
        assertTrue(service.checkNow());
        deliver();
        assertTrue(service.state().available());
        assertNull(service.state().nextCheck());
        clock.time = START.plusSeconds(43200);
        assertFalse(service.state().available());
        assertNotNull(service.state().result());
        assertNull(UpdateNotifications.recommended(service.state()));
        clock.time = START.plus(Duration.ofDays(8));
        assertNull(service.state().result());
        assertEquals(1, calls.get());
    }

    @Test void manualConfirmationExpiryAndClockRollbackCannotLeaveActionableResults() throws Exception {
        var clock = new TestClock();
        clock.time = START.plus(Duration.ofHours(47));
        var env = new Environment(ENV.installed(), "26.3", ENV.loader(), 25);
        start(clock, env, AUTO_PREF, false, (tag, now) -> ok());
        deliver();
        assertTrue(service.checkNow());
        deliver();
        assertTrue(service.state().available());
        clock.time = START.plus(Duration.ofHours(48)).plusSeconds(1);
        assertFalse(service.state().available());
        assertTrue(service.checkNow());
        deliver();
        assertTrue(service.state().available());
        clock.time = START.minusSeconds(1);
        assertFalse(service.state().available());
        assertNull(service.state().result());
        assertEquals(2, calls.get());
    }

    @Test void closingDuringFetchPreservesGoodCacheAndDoesNotCreateBackoff() throws Exception {
        UpdateCache.EMPTY.accepted(ok(), START).write(file());
        var original = Files.readString(file());
        var entered = new CompletableFuture<Thread>();
        start(START.plusSeconds(43200), true, (tag, now) -> {
            entered.complete(Thread.currentThread());
            new CountDownLatch(1).await(10, TimeUnit.SECONDS);
            return ok();
        });
        deliver();
        Thread worker = entered.get(5, TimeUnit.SECONDS);
        service.close();
        assertTrue(worker.join(Duration.ofSeconds(5)));
        assertEquals(original, Files.readString(file()));
        assertTrue(client.isEmpty());
        start(START.plusSeconds(43201), true, (tag, now) -> ok());
        deliver();
        deliver();
        assertEquals(SUCCESS, service.state().phase());
    }

    @Test void expiredHistoryStillRejectsRollbackAndConflictingRevisionsAfterRestart() throws Exception {
        var late = START.plus(Duration.ofDays(8));
        UpdateCache.EMPTY.accepted(ok(), START).failed(late, null).write(file());
        var recovered = UpdateCache.read(file(), late);
        assertNull(recovered.body());
        assertNull(recovered.etag());
        for (String bad : new String[]{sample().replace("\"revision\": 7", "\"revision\": 6"),
                sample().replace("123", "124")}) {
            assertThrows(IllegalArgumentException.class,
                    () -> recovered.accepted(new UpdateSource.Response(200, bad, null, null), late));
        }
        assertEquals(7, recovered.accepted(ok(), late).manifest().revision());
        var newer = sample().replace("\"revision\": 7", "\"revision\": 8");
        assertEquals(8, recovered.accepted(new UpdateSource.Response(200, newer, null, null), late).manifest().revision());
    }

    @Test void orphanValidatorIsDroppedAndFullRequestCanRecover() throws Exception {
        Files.createDirectories(file().getParent());
        Files.writeString(file(), "{\"etag\":\"\\\"v7\\\"\"}");
        start(START, true, (tag, now) -> tag == null ? ok() : new UpdateSource.Response(304, null, null, null));
        deliver();
        deliver();
        assertEquals(SUCCESS, service.state().phase());
        assertEquals(1, calls.get());
    }

    @Test void legacyCacheDerivesBaselineAndRemainsUsableForConditionalRequests() throws Exception {
        Files.createDirectories(file().getParent());
        var old = new com.google.gson.JsonObject();
        old.addProperty("body", sample());
        old.addProperty("success", START.toString());
        old.addProperty("etag", "\"v7\"");
        Files.writeString(file(), old.toString());
        var saved = UpdateCache.read(file(), START);
        assertEquals(7, saved.baseline().number());
        var response = new UpdateSource.Response(304, null, "W/\"v7\"", null);
        var renewed = saved.accepted(response, START.plusSeconds(30));
        renewed.write(file());
        var dayEight = START.plus(Duration.ofDays(8));
        var expired = UpdateCache.read(file(), dayEight);
        assertNull(expired.etag());
        assertNull(expired.manifest());
        assertEquals(saved.baseline(), expired.baseline());
        assertThrows(IllegalArgumentException.class, () -> expired.accepted(response, dayEight));
        assertEquals(7, expired.accepted(ok(), dayEight).manifest().revision());
    }

    @Test void changedCachedBodyLosesValidatorButKeepsBaselineAndThrottle() throws Exception {
        var retry = START.plusSeconds(7200);
        UpdateCache.EMPTY.accepted(ok(), START).failed(START, retry).write(file());
        var record = com.google.gson.JsonParser.parseString(Files.readString(file())).getAsJsonObject();
        var changed = sample().replace("123", "124");
        record.addProperty("body", changed);
        Files.writeString(file(), record.toString());
        var saved = UpdateCache.read(file(), START);
        assertNull(saved.etag());
        assertNull(saved.manifest());
        assertEquals(retry, saved.retryAfter());
        assertThrows(IllegalArgumentException.class, () -> saved.accepted(
                new UpdateSource.Response(200, changed, null, null), retry));
    }

    @Test void disabledManualCheckLosesActionsAtAutoFallbackAndExposesNoInstalledLink() throws Exception {
        var clock = new TestClock();
        clock.time = START.plusSeconds(43199);
        var body = sample().replace("0.6.1", "0.6.0");
        start(clock, ENV, AUTO_PREF, false, (tag, time) -> new UpdateSource.Response(200,
                calls.get() == 1 ? sample() : body.replace("\"revision\": 7", "\"revision\": 8"), null, null));
        deliver();
        assertTrue(service.checkNow());
        deliver();
        assertEquals(Status.WAITING, service.state().result().status());
        clock.time = clock.time.plusSeconds(1);
        assertEquals(UNCHECKED, service.state().phase());
        assertEquals(1, calls.get());
        clock.time = clock.time.plusSeconds(15);
        assertTrue(service.checkNow());
        deliver();
        assertEquals("v0.6.0", service.installedTag());
        clock.time = clock.time.plusSeconds(43200);
        assertNull(service.installedTag());
        assertNull(service.state().nextCheck());
        assertEquals(2, calls.get());
    }

    @Test void lateSuccessAfterCloseDoesNotReplaceCacheEvenIfSourceSwallowsInterrupt() throws Exception {
        var entered = new CompletableFuture<Thread>();
        start(START, true, (tag, now) -> {
            entered.complete(Thread.currentThread());
            try {
                new CountDownLatch(1).await(10, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
                // Simulate a transport which completes despite cancellation.
            }
            return ok();
        });
        deliver();
        Thread worker = entered.get(5, TimeUnit.SECONDS);
        service.close();
        assertTrue(worker.join(Duration.ofSeconds(5)));
        assertFalse(Files.exists(file()));
        assertTrue(client.isEmpty());
    }

    @Test void extremeRetryValuesInCacheCannotLockChecksPermanently() throws Exception {
        Files.createDirectories(file().getParent());
        Files.writeString(file(), "{\"failure\":\"" + START + "\",\"retryAfter\":\"" + Instant.MAX + "\"}");
        start(START.plusSeconds(1), true, (tag, now) -> ok());
        deliver();
        assertEquals(START.plus(Duration.ofDays(30)), service.manualDeadline());
        assertFalse(service.checkNow());
        assertEquals(0, calls.get());
    }

    @Test void cancelledTransportDoesNotSpinOrPersistAFailure() throws Exception {
        start(START, true, (tag, clock) -> {
            if (calls.get() == 1) throw new CancellationException();
            return ok();
        });
        deliver();
        deliver();
        assertEquals(UNCHECKED, service.state().phase());
        assertEquals(START.plusSeconds(1800), service.state().nextCheck());
        assertFalse(Files.exists(file()));
        assertTrue(service.checkNow());
        deliver();
        assertEquals(SUCCESS, service.state().phase());
        assertEquals(2, calls.get());
    }

    @Test void inconsistent304ClearsValidatorUntilNextFullResponse() throws Exception {
        UpdateCache.EMPTY.accepted(ok(), START).write(file());
        start(START.plusSeconds(43200), true, (tag, now) ->
                tag == null ? ok() : new UpdateSource.Response(304, null, "\"other\"", null));
        deliver();
        deliver();
        assertEquals(FAILED, service.state().phase());
        assertNull(UpdateCache.read(file(), START.plusSeconds(43200)).etag());
        assertTrue(service.checkNow());
        deliver();
        assertEquals(SUCCESS, service.state().phase());
        assertEquals(2, calls.get());
    }

    private void deliver() throws InterruptedException {
        Runnable callback = client.poll(5, TimeUnit.SECONDS);
        assertNotNull(callback);
        callback.run();
    }

    @AfterEach void close() {
        if (service != null) service.close();
    }

    @Test void disabledStartAndManualRefreshCoalesceAndRespectCooldown() throws Exception {
        Thread owner = Thread.currentThread();
        start(START, false, (tag, now) -> {
            assertNotSame(owner, Thread.currentThread());
            return ok();
        });
        deliver();
        assertEquals(0, calls.get());
        assertTrue(service.checkNow());
        assertEquals(START.plusSeconds(10), service.manualDeadline());
        assertFalse(service.checkNow());
        assertEquals(CHECKING, service.state().phase());
        deliver();
        assertEquals(SUCCESS, service.state().phase());
        assertFalse(service.checkNow());
        assertNull(service.state().nextCheck());
        assertEquals(1, calls.get());
    }

    @Test void latestPreferencesWinAndDisablingCancelsScheduledRefresh() throws Exception {
        start(START, true, (tag, now) -> ok());
        deliver();
        service.configure(prefs(GITHUB), false);
        deliver();
        assertEquals(GITHUB, service.state().result().destination());
        assertFalse(service.state().available());
        assertNull(service.state().nextCheck());
        service.configure(AUTO_PREF, true);
        assertEquals(Status.WAITING, service.state().result().status());
        assertEquals(START.plusSeconds(1800), service.state().nextCheck());
        service.configure(prefs(GITHUB), true);
        assertEquals(START.plusSeconds(43200), service.state().nextCheck());
        service.configure(prefs(GITHUB), false);
        assertNull(service.state().nextCheck());
        assertEquals(1, calls.get());
    }

    @Test void restartHonorsDeadlineAndRevalidatesWithEtag() throws Exception {
        Instant at = START.plusSeconds(43190);
        UpdateCache.EMPTY.accepted(ok(), at).write(file());
        start(at, true, (tag, now) -> ok());
        deliver();
        assertEquals(START.plusSeconds(43200), service.state().nextCheck());
        assertEquals(0, calls.get());
        start(START.plusSeconds(43200), true, (tag, now) -> {
            assertEquals("\"v7\"", tag);
            return new UpdateSource.Response(304, null, null, null);
        });
        deliver();
        deliver();
        assertTrue(service.state().available());
        assertEquals(GITHUB, service.state().result().destination());
        assertEquals(START.plusSeconds(86400), service.state().nextCheck());
    }

    @Test void failureKeepsHistoryButDoesNotNotifyOrOverrideThrottle() throws Exception {
        UpdateCache.EMPTY.accepted(ok(), START).write(file());
        Instant late = START.plus(Duration.ofDays(1));
        start(late, true, (tag, clock) -> new UpdateSource.Response(429, null, null, clock.instant().plusSeconds(7200)));
        deliver();
        deliver();
        var state = service.state();
        assertEquals(FAILED, state.phase());
        assertEquals(UpdateState.Failure.RATE_LIMIT, state.failure());
        assertEquals(Status.AVAILABLE, state.result().status());
        assertFalse(state.available());
        assertEquals(late.plusSeconds(7200), state.nextCheck());
        assertEquals(late.plusSeconds(7200), service.manualDeadline());
        assertFalse(service.checkNow());
        start(late.plusSeconds(1), true, (tag, now) -> ok());
        deliver();
        assertEquals(late.plusSeconds(7200), service.state().nextCheck());
        assertEquals(1, calls.get());
        start(START.plus(Duration.ofDays(8)), true, (tag, now) -> { throw new TimeoutException(); });
        deliver();
        deliver();
        assertNull(service.state().result());
        assertEquals(UpdateState.Failure.TIMEOUT, service.state().failure());
        assertEquals(START.plus(Duration.ofDays(8)).plusSeconds(1800), service.state().nextCheck());
    }

    @Test void corruptedCacheAndUnexpected304RecoverOnRetry() throws Exception {
        Files.createDirectories(file().getParent());
        Files.writeString(file(), "{broken");
        start(START, true, (tag, now) -> {
            assertNull(tag);
            return calls.get() == 1 ? new UpdateSource.Response(304, null, null, null) : ok();
        });
        deliver();
        deliver();
        assertEquals(UpdateState.Failure.INVALID_DATA, service.state().failure());
        assertTrue(service.checkNow());
        deliver();
        assertEquals(SUCCESS, service.state().phase());
        assertEquals(7, UpdateCache.read(file(), START).manifest().revision());
    }

    @Test void rejectRollbackOrConflictWithoutReplacingLastGoodManifest() throws Exception {
        UpdateCache.EMPTY.accepted(ok(), START).write(file());
        for (String bad : new String[]{sample().replace("\"revision\": 7", "\"revision\": 6"),
                sample().replace("123", "124"), "<html>bad gateway</html>",
                sample().replace("\"revision\": 7", "\"revision\": 7, \"revision\": 8"),
                sample().replace("\"revision\": 7", "\"revision\": 8")
                        .replace("\"publishedAt\": \"2027-01-01T00:00:00Z\"", "\"publishedAt\": \"" + Instant.MIN + "\"")}) {
            start(START, false, (tag, now) -> new UpdateSource.Response(200, bad, null, null));
            deliver();
            assertTrue(service.checkNow());
            deliver();
            assertEquals(FAILED, service.state().phase());
            assertEquals(UpdateState.Failure.INVALID_DATA, service.state().failure());
            assertFalse(service.state().available());
            assertEquals(sample(), UpdateCache.read(file(), START).body());
        }
    }

    @Test void clockRollbackAndFixedPlatformPolling() throws Exception {
        UpdateCache cache = UpdateCache.EMPTY.accepted(ok(), START);
        assertEquals(START.minusSeconds(5), UpdateService.due(cache, ENV, AUTO_PREF, START.minusSeconds(5)));
        Instant late = START.plus(Duration.ofHours(48));
        assertEquals(late.plusSeconds(43200), UpdateService.due(cache.accepted(ok(), late), ENV, prefs(CURSEFORGE), late));
        assertEquals(START.plusSeconds(1800), UpdateService.due(cache, ENV, prefs(CURSEFORGE), START));
    }

    @Test void recheckBeforeServingAnExpiredConfirmation() throws Exception {
        var other = new Environment(ENV.installed(), "26.3", ENV.loader(), 25);
        var cache = UpdateCache.EMPTY.accepted(ok(), START.plus(Duration.ofHours(47)));
        assertEquals(START.plus(Duration.ofHours(48)).plusNanos(1),
                UpdateService.due(cache, other, AUTO_PREF, cache.success()));
    }

    @Test void disabledWhileLoadingAndManualBeforeCacheRead() throws Exception {
        start(START, true, (tag, now) -> ok());
        service.configure(AUTO_PREF, false);
        deliver();
        assertEquals(0, calls.get());
        start(START, false, (tag, now) -> ok());
        assertTrue(service.checkNow());
        assertFalse(service.checkNow());
        deliver();
        deliver();
        assertEquals(SUCCESS, service.state().phase());
        assertEquals(1, calls.get());
    }

    @Test void networkErrorAndHttpFailureAreNotCurrent() throws Exception {
        start(START, true, (tag, now) -> {
            if (calls.get() == 1) throw new IOException("offline");
            return new UpdateSource.Response(404, null, null, null);
        });
        deliver();
        deliver();
        assertEquals(UpdateState.Failure.NETWORK, service.state().failure());
        assertTrue(service.checkNow());
        deliver();
        assertEquals(UpdateState.Failure.HTTP, service.state().failure());
        assertEquals(FAILED, service.state().phase());
        assertNull(service.state().result());
    }

    @Test void writeFailureDoesNotDiscardValidResult() throws Exception {
        Files.writeString(file().getParent(), "not a directory");
        start(START, true, (tag, now) -> ok());
        deliver();
        deliver();
        assertTrue(service.state().diskError());
        assertEquals(SUCCESS, service.state().phase());
    }

    @Test void closedClientIgnoresLateCallbacks() throws Exception {
        start(START, true, (tag, now) -> ok());
        deliver();
        var queued = client.poll(5, TimeUnit.SECONDS);
        assertNotNull(queued);
        service.close();
        queued.run();
        assertFalse(service.state().available());
        assertFalse(service.checkNow());
        assertEquals(1, calls.get());
    }

    @Test void unknownBuildDoesNotGuessVersionOrRequest() {
        service = new UpdateService(client::add, (tag, now) -> fail(), file(), Clock.systemUTC(), null, AUTO_PREF, true);
        assertEquals(UNKNOWN_VERSION, service.state().phase());
        assertFalse(service.checkNow());
    }
}
