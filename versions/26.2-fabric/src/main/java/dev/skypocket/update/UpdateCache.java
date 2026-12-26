package dev.skypocket.update;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.Strictness;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;

/** History expires independently of the last accepted revision and its exact UTF-8 content. */
record UpdateCache(String body, UpdateManifest manifest, String etag, Instant success,
                   Instant failure, Instant retryAfter, Revision baseline) {
    static final UpdateCache EMPTY = new UpdateCache(null, null, null, null, null, null, null);
    private static final Gson JSON = new GsonBuilder().setStrictness(Strictness.STRICT).disableHtmlEscaping().create();
    private record Stored(String body, String etag, String success, String failure, String retryAfter, Revision baseline) {}

    record Revision(long number, String sha256) {
        static Revision of(UpdateManifest manifest, String body) {
            try {
                byte[] digest = MessageDigest.getInstance("SHA-256").digest(body.getBytes(StandardCharsets.UTF_8));
                return new Revision(manifest.revision(), HexFormat.of().formatHex(digest));
            } catch (NoSuchAlgorithmException unavailable) {
                throw new IllegalStateException(unavailable);
            }
        }
    }

    static UpdateCache read(Path path, Instant now) {
        try {
            if (Files.size(path) > 2L * UpdateManifest.MAX_BYTES + 4096) return EMPTY;
            Stored data = JSON.fromJson(Files.readString(path), Stored.class);
            Revision baseline = data.baseline;
            if (baseline != null && (baseline.number <= 0 || baseline.sha256 == null
                    || !baseline.sha256.matches("[0-9a-f]{64}"))) baseline = null;
            Instant failure = parse(data.failure);
            if (failure != null && failure.isAfter(now)) failure = null;
            Instant retry = failure == null ? null : UpdateSource.validRetry(parse(data.retryAfter), failure);
            Instant success = parse(data.success);
            if (success != null && data.body != null && !success.isAfter(now)) {
                try {
                    UpdateManifest manifest = UpdateManifest.parse(data.body, success);
                    Revision actual = Revision.of(manifest, data.body);
                    // Old cache files have no baseline. Derive it only from validated content.
                    if (baseline == null || baseline.equals(actual)) {
                        return new UpdateCache(data.body, manifest, validTag(data.etag), success,
                                failure, retry, actual).withoutExpiredHistory(now);
                    }
                } catch (IllegalArgumentException invalidBody) {
                    // Keep independent throttling and revision data, but never reuse this ETag.
                }
            }
            return new UpdateCache(null, null, null, null, failure, retry, baseline);
        } catch (IOException | RuntimeException invalid) {
            return EMPTY;
        }
    }

    private static Instant parse(String value) {
        if (value == null) return null;
        try {
            Instant instant = Instant.parse(value);
            return instant.isBefore(Instant.EPOCH) ? null : instant;
        } catch (java.time.format.DateTimeParseException invalid) {
            return null;
        }
    }
    private static String format(Instant value) { return value == null ? null : value.toString(); }
    private static String validTag(String tag) {
        return tag != null && tag.matches("(?:W/)?\"[!#-~]{0,512}\"") ? tag : null;
    }

    UpdateCache accepted(UpdateSource.Response response, Instant now) {
        if (response.status() == 304 && hasHistory(now) && etag != null) {
            String returned = response.etag();
            if (returned != null && !etag.replaceFirst("^W/", "").equals(returned.replaceFirst("^W/", ""))) {
                throw new IllegalArgumentException("Mismatched ETag");
            }
            return new UpdateCache(body, manifest, etag, now, null, null, baseline);
        }
        if (response.status() != 200) throw new IllegalArgumentException("HTTP " + response.status());
        UpdateManifest next = UpdateManifest.parse(response.body(), now);
        Revision revision = Revision.of(next, response.body());
        if (baseline != null && (revision.number < baseline.number
                || revision.number == baseline.number && !revision.equals(baseline))) {
            throw new IllegalArgumentException("Conflicting revision");
        }
        return new UpdateCache(response.body(), next, validTag(response.etag()), now, null, null, revision);
    }

    boolean hasHistory(Instant now) {
        return success != null && !success.isAfter(now) && !success.isBefore(now.minus(UpdatePolicy.HISTORY));
    }

    UpdateCache withoutExpiredHistory(Instant now) {
        return success == null || hasHistory(now) ? this
                : new UpdateCache(null, null, null, null, failure, retryAfter, baseline);
    }

    UpdateCache withoutValidator() {
        return new UpdateCache(body, manifest, null, success, failure, retryAfter, baseline);
    }

    UpdateCache failed(Instant now, Instant retry) {
        return new UpdateCache(body, manifest, etag, success, now, UpdateSource.validRetry(retry, now), baseline)
                .withoutExpiredHistory(now);
    }

    void write(Path file) throws IOException {
        var data = new Stored(body, etag, format(success), format(failure), format(retryAfter), baseline);
        atomicWrite(file, JSON.toJson(data));
    }

    static void atomicWrite(Path file, String text) throws IOException {
        Path dir = Files.createDirectories(file.toAbsolutePath().getParent());
        Path temp = Files.createTempFile(dir, "update-", ".tmp");
        try {
            Files.writeString(temp, text);
            if (Thread.currentThread().isInterrupted()) throw new java.io.InterruptedIOException("Cancelled cache write");
            Files.move(temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
