package dev.skypocket.diagnostics;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;

import static java.nio.file.StandardOpenOption.CREATE_NEW;

/** Client thread only. Each JSON line is [tick, milliseconds, event, ...fields]. */
final class BlazeTrace {
    private static final Gson JSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final int MAX_TICKS = 20 * 60 * 10;
    private static final long MAX_BYTES = 64L * 1024 * 1024;
    private final OutputStream out;
    private final long start = System.nanoTime();
    final Path file;
    int tick;
    long bytes;
    private int particles;
    private int dropped;
    private IOException failure;

    BlazeTrace(Path dir) throws IOException {
        Files.createDirectories(dir);
        file = dir.resolve("blaze-" + System.currentTimeMillis() + ".jsonl");
        out = new BufferedOutputStream(Files.newOutputStream(file, CREATE_NEW), 65536);
        event("start", 1, Instant.now().toString());
    }

    boolean acceptParticle() {
        if (particles++ < 256) return true;
        dropped++;
        return false;
    }

    void event(String type, Object... fields) {
        if (failure != null || (bytes >= MAX_BYTES && !"stop".equals(type))) return;
        var row = new java.util.ArrayList<Object>(fields.length + 3);
        row.add(tick);
        row.add((System.nanoTime() - start) / 1_000_000);
        row.add(type);
        java.util.Collections.addAll(row, fields);
        try {
            byte[] line = (JSON.toJson(row) + "\n").getBytes(StandardCharsets.UTF_8);
            out.write(line);
            bytes += line.length;
        } catch (IOException e) {
            failure = e;
        }
    }

    private void reportDrops() {
        if (dropped > 0) event("particlesDropped", dropped);
        particles = dropped = 0;
    }

    String advance() {
        reportDrops();
        if (++tick % 20 == 0) {
            try {
                out.flush();
            } catch (IOException e) {
                failure = e;
            }
        }
        if (failure != null) return "write error";
        if (bytes >= MAX_BYTES) return "size limit";
        return tick >= MAX_TICKS ? "time limit" : null;
    }

    String finish(String reason) {
        reportDrops();
        event("stop", reason);
        try {
            out.close();
        } catch (IOException e) {
            failure = e;
        }
        return failure == null ? "Stopped (" + reason + ") " + file : "Write failed " + file + " " + failure;
    }
}
