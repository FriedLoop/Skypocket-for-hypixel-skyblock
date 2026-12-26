package dev.skypocket.update;

import java.io.IOException;
import java.net.http.HttpTimeoutException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.*;

import static dev.skypocket.update.UpdateResolver.*;
import static dev.skypocket.update.UpdateState.*;

/** State, preferences and timers are coordinated on the client thread. Only the worker touches disk or HTTP. */
public final class UpdateService implements AutoCloseable {
    private final ScheduledThreadPoolExecutor worker = new ScheduledThreadPoolExecutor(1,
            Thread.ofPlatform().daemon().name("SkyPocket-updates").factory());
    private final Executor client;
    private final UpdateSource source;
    private final Path path;
    private final Clock clock;
    private final Environment env;
    private Preferences prefs;
    private UpdateCache cache = UpdateCache.EMPTY;
    private boolean enabled, loaded, running, manualPending, diskError;
    private volatile boolean closed;
    private boolean manualResult;
    private Instant freshUntil;
    private Instant lastManual;
    private ScheduledFuture<?> timer;
    private Failure error = Failure.NONE;
    private UpdateState state = new UpdateState(Phase.UNCHECKED, null, null, null, Failure.NONE, false);

    public UpdateService(Executor client, UpdateSource source, Path path, Clock clock,
                         Environment env, Preferences preferences, boolean enabled) {
        this.client = client;
        worker.setRemoveOnCancelPolicy(true);
        this.source = source;
        this.path = path;
        this.clock = clock;
        this.env = env;
        this.prefs = preferences;
        this.enabled = enabled;
        if (env == null) {
            state = new UpdateState(Phase.UNKNOWN_VERSION, null, null, null, Failure.NONE, false);
            return;
        }
        worker.execute(() -> {
            UpdateCache saved = UpdateCache.read(path, clock.instant());
            client.execute(() -> {
                if (closed) return;
                cache = saved;
                loaded = true;
                if (cache.failure() != null) error = cache.retryAfter() == null ? Failure.PREVIOUS : Failure.RATE_LIMIT;
                if (manualPending) checkNow();
                else refresh();
            });
        });
    }

    /** Expire on access even with automatic checks off or a delayed timer. Never start I/O here. */
    public UpdateState state() {
        if (state.result() != null) {
            Instant now = clock.instant();
            boolean history = cache.hasHistory(now);
            if (!history || state.phase() == Phase.SUCCESS && !now.isBefore(freshUntil)) {
                Phase phase = state.phase() == Phase.SUCCESS ? Phase.UNCHECKED : state.phase();
                state = new UpdateState(phase, history ? state.result() : null, history ? cache.success() : null,
                        state.nextCheck(), state.failure(), state.diskError());
            }
        }
        return state;
    }
    public Environment environment() { return env; }

    public String installedTag() {
        if (env == null || cache.manifest() == null || state().phase() != Phase.SUCCESS) return null;
        for (var entry : cache.manifest().releases()) {
            if (entry.version().equals(env.installed()) && entry.minecraft().containsKey(env.minecraft())) {
                return entry.githubTag();
            }
        }
        return null;
    }

    /** Manual requests share this deadline with the UI, including when automatic checks are off. */
    public Instant manualDeadline() {
        Instant retry = cache.retryAfter();
        if (lastManual == null || clock.instant().isBefore(lastManual)) return retry;
        Instant cooldown = lastManual.plus(UpdatePolicy.MANUAL_COOLDOWN);
        return retry != null && retry.isAfter(cooldown) ? retry : cooldown;
    }

    public void configure(Preferences preferences, boolean automatic) {
        if (closed) return;
        if (enabled && !automatic) manualResult = false;
        prefs = preferences;
        enabled = automatic;
        refresh();
    }

    public boolean checkNow() {
        if (closed || env == null || running) return false;
        if (!loaded) {
            if (manualPending) return false;
            manualPending = true;
            state = new UpdateState(Phase.CHECKING, null, null, null, Failure.NONE, false);
            return true;
        }
        Instant now = clock.instant();
        Instant deadline = manualDeadline();
        if (deadline != null && now.isBefore(deadline)) {
            refresh();
            return false;
        }
        lastManual = now;
        request(true);
        return true;
    }

    static Instant due(UpdateCache cache, Environment env, Preferences prefs, Instant now) {
        if (cache.failure() != null && !cache.failure().isAfter(now)) {
            Instant retry = cache.failure().plus(UpdatePolicy.FAILURE_BACKOFF);
            return cache.retryAfter() != null && cache.retryAfter().isAfter(retry) ? cache.retryAfter() : retry;
        }
        Instant checked = cache.success();
        if (checked == null || checked.isAfter(now)) return now;
        // Reconstruct waiting at the last check, even if the deadline passed while the game was closed.
        Result result = resolve(cache.manifest(), env, prefs, checked);
        Instant next = checked.plus(UpdatePolicy.CHECK_INTERVAL);
        if (result.pending() != null && checked.isBefore(result.pending().release().publishedAt().plus(UpdatePolicy.PENDING_WINDOW))) {
            next = checked.plus(UpdatePolicy.PENDING_POLL);
        }
        if (result.nextDeadline() != null && result.nextDeadline().isBefore(next)) next = result.nextDeadline();
        if (result.destination() == Platform.CURSEFORGE && result.recommended().build().apiVerifiedAt() != null) {
            Instant expires = result.recommended().build().apiVerifiedAt().plus(UpdatePolicy.API_CONFIRMATION_TTL).plusNanos(1);
            if (expires.isBefore(next)) next = expires;
        }
        return next;
    }

    private void refresh() {
        if (!loaded || closed) return;
        if (timer != null) timer.cancel(false);
        Instant now = clock.instant();
        Instant due = due(cache, env, prefs, now);
        if (!running && enabled && !due.isAfter(now)) {
            request(false);
            return;
        }
        Instant next = null;
        if (!running && enabled) next = schedule(now, due);
        boolean history = cache.hasHistory(now);
        freshUntil = due;
        Phase phase = Phase.UNCHECKED;
        if (running) phase = Phase.CHECKING;
        else if (error != Failure.NONE) phase = Phase.FAILED;
        else if ((enabled || manualResult) && history && due.isAfter(now)) phase = Phase.SUCCESS;
        state = new UpdateState(phase, history ? resolve(cache.manifest(), env, prefs, now) : null,
                history ? cache.success() : null, next, error, diskError);
    }

    private Instant schedule(Instant now, Instant due) {
        long delay = Math.max(1, Duration.between(now, due).toMillis());
        timer = worker.schedule(() -> client.execute(this::refresh), delay, TimeUnit.MILLISECONDS);
        return due;
    }

    private void cancelled() {
        if (closed) return;
        running = false;
        manualResult = false;
        // An independently cancelled transport must not cause an immediate retry loop or a disk failure entry.
        Instant now = clock.instant();
        Instant next = enabled ? schedule(now, now.plus(UpdatePolicy.FAILURE_BACKOFF)) : null;
        state = new UpdateState(Phase.UNCHECKED, state.result(), state.lastSuccess(), next, Failure.NONE, diskError);
    }

    private void request(boolean manual) {
        manualResult = manual;
        running = true;
        refresh();
        UpdateCache previous = cache.withoutExpiredHistory(clock.instant());
        worker.execute(() -> {
            if (closed) return;
            Outcome outcome;
            try {
                outcome = fetch(previous);
            } catch (InterruptedException | CancellationException cancelled) {
                if (cancelled instanceof InterruptedException) Thread.currentThread().interrupt();
                if (!closed) client.execute(this::cancelled);
                return;
            }
            if (closed) return;
            boolean failedWrite = false;
            try {
                outcome.cache.write(path);
            } catch (IOException | RuntimeException unavailable) {
                failedWrite = true;
            }
            if (closed) return;
            boolean failed = failedWrite;
            client.execute(() -> {
                if (closed) return;
                running = false;
                cache = outcome.cache;
                error = outcome.failure;
                diskError = failed;
                refresh();
            });
        });
    }

    private record Outcome(UpdateCache cache, Failure failure) {}

    private Outcome fetch(UpdateCache previous) throws InterruptedException {
        UpdateSource.Response response;
        try {
            response = source.fetch(previous.etag(), clock);
        } catch (Exception ex) {
            Throwable cause = ex instanceof ExecutionException ? ex.getCause() : ex;
            if (cause instanceof InterruptedException interrupted) throw interrupted;
            if (cause instanceof CancellationException cancelled) throw cancelled;
            boolean timeout = cause instanceof TimeoutException || cause instanceof HttpTimeoutException;
            return new Outcome(previous.failed(clock.instant(), null), timeout ? Failure.TIMEOUT : Failure.NETWORK);
        }
        Instant now = clock.instant();
        if (response.status() != 200 && response.status() != 304) {
            return new Outcome(previous.failed(now, response.retryAfter()),
                    response.status() == 429 ? Failure.RATE_LIMIT : Failure.HTTP);
        }
        try {
            return new Outcome(previous.accepted(response, now), Failure.NONE);
        } catch (RuntimeException invalid) {
            if (response.status() == 304) previous = previous.withoutValidator();
            return new Outcome(previous.failed(now, null), Failure.INVALID_DATA);
        }
    }

    @Override public void close() {
        closed = true;
        state = new UpdateState(Phase.UNCHECKED, null, null, null, Failure.NONE, false);
        if (timer != null) timer.cancel(false);
        worker.shutdownNow();
    }
}
