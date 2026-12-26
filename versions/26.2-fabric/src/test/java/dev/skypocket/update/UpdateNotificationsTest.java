package dev.skypocket.update;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static dev.skypocket.update.UpdateResolver.*;
import static dev.skypocket.update.UpdateState.*;
import static dev.skypocket.update.UpdateVersion.parse;
import static org.junit.jupiter.api.Assertions.*;

class UpdateNotificationsTest {
    @TempDir Path dir;
    private final List<UpdateNotifications.Notice> messages = new ArrayList<>();
    private Path file() { return dir.resolve("update-state.json"); }

    private UpdateNotifications start(String mc, String version, boolean enabled) {
        return new UpdateNotifications(file(), mc, parse(version), enabled, Runnable::run, error -> fail(error));
    }

    private UpdateNotifications start(String version) {
        return start("26.3", version, true);
    }

    private void show(UpdateNotifications session, UpdateState state) {
        session.deliver(state, true, true, true, messages::add);
    }

    private static UpdateState state(String version, Platform platform, Phase phase, Status status) {
        var build = new UpdateManifest.Build(parse("0.20.0"), 25, 123L);
        var release = new UpdateManifest.Release(parse(version), "v" + version, Instant.EPOCH, Map.of("26.3", build));
        var result = new Result(status, new Candidate(release, build), platform, null, null, null);
        return new UpdateState(phase, result, Instant.EPOCH, null, Failure.NONE, false);
    }

    private static UpdateState available(String version) {
        return state(version, Platform.CURSEFORGE, Phase.SUCCESS, Status.AVAILABLE);
    }

    @Test void firstLaunchSameVersionAndDowngradeAreSilentButDowngradeSetsTheBaseline() {
        for (String v : List.of("0.6.0", "0.6.0", "0.5.0")) show(start(v), null);
        assertTrue(messages.isEmpty());
        show(start("0.6.0"), null);
        show(start("0.6.0"), null);
        assertEquals(List.of(new UpdateNotifications.Notice(parse("0.6.0"), true, null)), messages);
    }

    @Test void prereleaseUpgradeSurvivesEarlyExitAndKeepsMinecraftVersionsSeparate() {
        start("0.6.0-beta.2");
        start("0.6.0");
        show(start("26.2", "0.6.0", true), null);
        assertTrue(messages.isEmpty());
        var next = start("0.6.0");
        next.deliver(null, false, true, false, messages::add);
        assertTrue(messages.isEmpty());
        next.deliver(null, true, true, false, messages::add);
        assertEquals(1, messages.size());
        assertTrue(messages.getFirst().upgraded());
        show(start("0.6.0"), null);
        assertEquals(1, messages.size());
    }

    @Test void disableClearsPendingEvenBeforeHistoryIsLoaded() {
        start("0.5.0");
        var io = new ArrayDeque<Runnable>();
        var session = new UpdateNotifications(file(), "26.3", parse("0.6.0"), true, io::add, error -> fail(error));
        session.deliver(null, false, false, true, messages::add);
        while (!io.isEmpty()) io.remove().run();
        show(session, null);
        show(start("0.6.0"), null);
        show(start("26.3", "0.6.1", false), null);
        show(start("0.6.1"), null);
        assertTrue(messages.isEmpty());
    }

    @Test void immediateShutdownDrainsLaunchThenAcknowledgementOnlyOnce() throws Exception {
        start("0.5.0");
        var errors = new ArrayList<Exception>();
        var session = new UpdateNotifications(file(), "26.3", parse("0.6.0"), true, errors::add);
        session.clearUpgrade();
        session.clearUpgrade();
        session.close();
        session.close();
        session.clearUpgrade();
        show(session, available("0.6.1"));
        assertTrue(errors.isEmpty());
        assertTrue(Files.readString(file()).contains("\"pending\":false"));
        show(start("0.6.0"), null);
        assertTrue(messages.isEmpty());
    }

    @Test void closeWithoutDeliveryKeepsUpgradeForNextLaunch() {
        start("0.5.0");
        var errors = new ArrayList<Exception>();
        new UpdateNotifications(file(), "26.3", parse("0.6.0"), true, errors::add).close();
        show(start("0.6.0"), null);
        assertTrue(errors.isEmpty());
        assertTrue(messages.getFirst().upgraded());
    }

    @Test void shutdownInterruptsAStalledQueueWithoutBlockingIndefinitely() throws Exception {
        var worker = Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon(true).factory());
        var started = new CountDownLatch(1);
        var unblock = new CountDownLatch(1);
        worker.execute(() -> {
            started.countDown();
            try { unblock.await(5, TimeUnit.SECONDS); }
            catch (InterruptedException expected) { Thread.currentThread().interrupt(); }
        });
        var errors = new ArrayList<Exception>();
        try {
            assertTrue(started.await(2, TimeUnit.SECONDS));
            var session = new UpdateNotifications(file(), "26.3", parse("0.6.0"), true, worker, errors::add);
            session.close();
            assertTrue(worker.awaitTermination(2, TimeUnit.SECONDS));
            assertInstanceOf(java.util.concurrent.TimeoutException.class, errors.getFirst());
            assertTrue(Files.notExists(file()));
        } finally {
            unblock.countDown();
            worker.shutdownNow();
        }
    }

    @Test void simultaneousNoticesAreCombinedOnlyAfterTheLocalRecordIsReady() {
        start("0.5.0");
        var io = new ArrayDeque<Runnable>();
        var session = new UpdateNotifications(file(), "26.3", parse("0.6.0"), true, io::add, error -> fail(error));
        show(session, available("0.6.1"));
        assertTrue(messages.isEmpty());
        io.remove().run();
        show(session, available("0.6.2"));
        io.remove().run();
        assertEquals(List.of(new UpdateNotifications.Notice(parse("0.6.0"), true, parse("0.6.2"))), messages);
    }

    @Test void noWorldDisabledChecksAndStaleSnapshotsCannotConsumeOrTriggerANotice() {
        var session = start("0.6.0");
        session.deliver(available("0.6.1"), false, true, true, messages::add);
        session.deliver(available("0.6.1"), true, true, false, messages::add);
        for (var phase : Phase.values()) {
            for (var status : Status.values()) {
                if (phase == Phase.SUCCESS && status == Status.AVAILABLE) continue;
                show(session, state("0.6.1", Platform.GITHUB, phase, status));
            }
        }
        assertTrue(messages.isEmpty());
        show(session, available("0.6.1"));
        assertEquals(1, messages.size());
    }

    @Test void lateResultsDoNotRepeatOnReconnectPlatformSwitchOrUnignore() {
        var session = start("0.6.0");
        show(session, null);
        show(session, state("0.6.1", Platform.GITHUB, Phase.SUCCESS, Status.AVAILABLE));
        session.deliver(null, false, true, true, messages::add);
        show(session, available("0.6.1"));
        show(session, state("0.6.1", Platform.CURSEFORGE, Phase.SUCCESS, Status.IGNORED));
        show(session, available("0.6.1"));
        show(session, available("0.6.2-beta.1"));
        show(session, available("0.6.1"));
        assertEquals(List.of(parse("0.6.1"), parse("0.6.2-beta.1")),
                messages.stream().map(UpdateNotifications.Notice::available).toList());
    }

    @Test void malformedHistoryDoesNotFabricateUpgradesAndDiskFailureDoesNotBlockAvailable() throws Exception {
        Files.writeString(file(), "{\"26.3\":{\"version\":\"broken\",\"pending\":true}}");
        show(start("0.6.0"), null);
        assertTrue(messages.isEmpty());
        var errors = new ArrayList<Exception>();
        var session = new UpdateNotifications(dir, "26.3", parse("0.6.0"), true, Runnable::run, errors::add);
        show(session, available("0.6.1"));
        assertEquals(1, errors.size());
        assertEquals(parse("0.6.1"), messages.getFirst().available());
    }

    @Test void realFixtureNotifiesOnlyForAReadyBuild() throws Exception {
        var now = UpdateServiceTest.START;
        var manifest = UpdateManifest.parse(UpdateServiceTest.sample(), now);
        for (String mc : List.of("26.2", "26.3")) {
            var result = resolve(manifest, new Environment(parse("0.6.0"), mc, parse("0.20.0"), 25),
                    new Preferences(UpdateVersion.Channel.BETA, Platform.AUTO, null), now);
            show(start(mc, "0.6.0", true), new UpdateState(Phase.SUCCESS, result, now, null, Failure.NONE, false));
            assertEquals(mc.equals("26.3") ? 1 : 0, messages.size());
        }
    }
}
