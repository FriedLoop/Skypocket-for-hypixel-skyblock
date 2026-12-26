package dev.skypocket.update;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.Strictness;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

/** One instance per client process and Minecraft version. No world or server identities are stored. */
public final class UpdateNotifications implements AutoCloseable {
    public record Notice(UpdateVersion installed, boolean upgraded, UpdateVersion available) {}

    private static final Gson JSON = new GsonBuilder().setStrictness(Strictness.STRICT).create();
    private final Set<UpdateVersion> announced = new HashSet<>();
    private final UpdateVersion installed;
    private final String minecraft;
    private final Path file;
    private final Executor io;
    private final Consumer<Exception> report;
    private final CompletableFuture<Boolean> pending;
    private boolean cleared;
    private boolean closed;

    public UpdateNotifications(Path file, String minecraft, UpdateVersion installed, boolean notifyUpgrade,
                               Consumer<Exception> report) {
        this(file, minecraft, installed, notifyUpgrade, Executors.newSingleThreadExecutor(
                Thread.ofPlatform().daemon(true).name("SkyPocket-update-state").factory()), report);
    }

    /** Takes ownership of a FIFO executor. Tests can also supply a synchronous queue. */
    UpdateNotifications(Path file, String minecraft, UpdateVersion installed, boolean notifyUpgrade,
                        Executor io, Consumer<Exception> report) {
        this.file = file;
        this.minecraft = minecraft;
        this.installed = installed;
        this.io = io;
        this.report = report;
        pending = CompletableFuture.supplyAsync(() -> recordLaunch(notifyUpgrade), io);
    }

    /** Persist before entering a world. A later launch can still deliver an unseen upgrade. */
    private boolean recordLaunch(boolean notifyUpgrade) {
        try {
            var root = read();
            boolean upgraded = notifyUpgrade && shouldNotify(root);
            write(root, upgraded);
            return upgraded;
        } catch (IOException | RuntimeException failure) {
            report.accept(failure);
            return false;
        }
    }

    private boolean shouldNotify(JsonObject root) {
        var entry = root.get(minecraft);
        if (entry == null || !entry.isJsonObject()) return false;
        var version = entry.getAsJsonObject().get("version");
        var unseen = entry.getAsJsonObject().get("pending");
        if (version == null || !version.isJsonPrimitive() || !version.getAsJsonPrimitive().isString()) return false;
        try {
            int order = installed.compareTo(UpdateVersion.parse(version.getAsString()));
            return order > 0 || order == 0 && unseen != null && unseen.isJsonPrimitive()
                    && unseen.getAsJsonPrimitive().isBoolean() && unseen.getAsBoolean();
        } catch (IllegalArgumentException malformed) {
            return false;
        }
    }

    private JsonObject read() throws IOException {
        if (Files.notExists(file)) return new JsonObject();
        if (Files.size(file) > 65536) throw new IOException("Oversized update state");
        try {
            var root = JSON.fromJson(Files.readString(file), JsonObject.class);
            if (root != null) return root;
        } catch (com.google.gson.JsonParseException invalid) {
            report.accept(invalid);
        }
        return new JsonObject();
    }

    private void write(JsonObject root, boolean unseen) throws IOException {
        var entry = new JsonObject();
        entry.addProperty("version", installed.toString());
        entry.addProperty("pending", unseen);
        if (entry.equals(root.get(minecraft))) return;
        root.add(minecraft, entry);
        UpdateCache.atomicWrite(file, JSON.toJson(root));
    }

    public void clearUpgrade() {
        if (closed || cleared) return;
        cleared = true;
        // Enqueue behind the launch read now, before close() stops accepting work.
        io.execute(() -> {
            if (!pending.getNow(false)) return;
            try {
                write(read(), false);
            } catch (IOException | RuntimeException failure) {
                report.accept(failure);
            }
        });
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        if (!(io instanceof ExecutorService worker)) return;
        worker.shutdown();
        try {
            if (!worker.awaitTermination(UpdatePolicy.NOTIFICATION_FLUSH.toMillis(), TimeUnit.MILLISECONDS)) {
                worker.shutdownNow();
                report.accept(new TimeoutException("Update notification state flush timed out"));
            }
        } catch (InterruptedException interrupted) {
            worker.shutdownNow();
            Thread.currentThread().interrupt();
            report.accept(interrupted);
        }
    }

    public static UpdateVersion recommended(UpdateState state) {
        return state != null && state.available() ? state.result().recommended().release().version() : null;
    }

    /** Called on the client thread. A late result uses the latest preferences, never a queued target. */
    public void deliver(UpdateState state, boolean ready, boolean notifyUpgrade, boolean notifyAvailable,
                        Consumer<Notice> display) {
        if (closed) return;
        if (!notifyUpgrade) clearUpgrade();
        if (!ready || !pending.isDone()) return;
        boolean upgraded = !cleared && pending.getNow(false);
        var target = notifyAvailable ? recommended(state) : null;
        if (announced.contains(target)) target = null;
        if (!upgraded && target == null) return;
        display.accept(new Notice(installed, upgraded, target));
        if (upgraded) clearUpgrade();
        if (target != null) announced.add(target);
    }
}
