package dev.skypocket.update;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.google.gson.Strictness;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;

/** Validated data only. Links are constructed locally from tags and file IDs. */
public record UpdateManifest(long revision, Instant generatedAt, List<Release> releases) {
    static final int MAX_BYTES = 256 * 1024;
    private static final int MAX_DEPTH = 32;
    private static final Instant END_EXCLUSIVE = Instant.parse("+10000-01-01T00:00:00Z");
    public record Release(UpdateVersion version, String githubTag, Instant publishedAt, Map<String, Build> minecraft) {
        public Release { minecraft = Map.copyOf(minecraft); }
    }
    public record Build(UpdateVersion loader, int javaVersion, Long curseforgeFileId, Instant apiVerifiedAt) {
        public Build(UpdateVersion loader, int javaVersion, Long curseforgeFileId) {
            this(loader, javaVersion, curseforgeFileId, null);
        }

        public boolean confirmedAt(Instant now) {
            return curseforgeFileId != null && (apiVerifiedAt == null
                    || !apiVerifiedAt.isBefore(now.minus(UpdatePolicy.API_CONFIRMATION_TTL)));
        }
    }

    public UpdateManifest { releases = List.copyOf(releases); }

    public static UpdateManifest parse(String json, Instant now) {
        if (json.getBytes(StandardCharsets.UTF_8).length > MAX_BYTES) throw new IllegalArgumentException("Manifest size");
        try (var reader = new JsonReader(new StringReader(json))) {
            reader.setStrictness(Strictness.STRICT);
            var root = readValue(reader, 0).getAsJsonObject();
            if (reader.peek() != JsonToken.END_DOCUMENT) throw new IllegalArgumentException("Trailing data");
            return read(root, now);
        } catch (IOException | RuntimeException invalid) {
            throw new IllegalArgumentException("Invalid update manifest", invalid);
        }
    }

    // Gson's tree parser silently replaces earlier members. Check decoded names before insertion.
    private static JsonElement readValue(JsonReader reader, int depth) throws IOException {
        if (depth > MAX_DEPTH) throw new IllegalArgumentException("Manifest nesting");
        return switch (reader.peek()) {
            case BEGIN_OBJECT -> {
                var object = new JsonObject();
                reader.beginObject();
                while (reader.hasNext()) {
                    String key = reader.nextName();
                    if (object.has(key)) throw new IllegalArgumentException("Duplicate member");
                    object.add(key, readValue(reader, depth + 1));
                }
                reader.endObject();
                yield object;
            }
            case BEGIN_ARRAY -> {
                var array = new JsonArray();
                reader.beginArray();
                while (reader.hasNext()) array.add(readValue(reader, depth + 1));
                reader.endArray();
                yield array;
            }
            case STRING, NUMBER, BOOLEAN, NULL -> JsonParser.parseReader(reader);
            default -> throw new IllegalArgumentException("Expected manifest value");
        };
    }

    private static Instant timestamp(JsonObject object, String key) {
        Instant value = Instant.parse(text(object, key));
        if (value.isBefore(Instant.EPOCH) || !value.isBefore(END_EXCLUSIVE)) throw new IllegalArgumentException(key);
        return value;
    }

    private static UpdateManifest read(JsonObject root, Instant now) {
        if (positive(root, "schemaVersion") != 1) throw new IllegalArgumentException("schemaVersion");
        Instant generated = timestamp(root, "generatedAt");
        if (generated.isAfter(now.plus(UpdatePolicy.CLOCK_SKEW))) throw new IllegalArgumentException("Future manifest");
        var releases = new ArrayList<Release>();
        var seen = new HashSet<UpdateVersion>();
        var files = new HashSet<Long>();
        for (var item : root.getAsJsonArray("releases")) {
            JsonObject entry = item.getAsJsonObject();
            var raw = text(entry, "version");
            var version = UpdateVersion.parse(raw);
            String tag = text(entry, "githubTag");
            Instant published = timestamp(entry, "publishedAt");
            if (!seen.add(version) || !raw.equals(version.toString()) || !UpdateVersion.parse(tag).equals(version)
                    || !version.channel().key().equals(text(entry, "channel"))
                    || published.isAfter(generated)) throw new IllegalArgumentException("Release metadata");
            var builds = new HashMap<String, Build>();
            for (var pair : entry.getAsJsonObject("minecraft").entrySet()) {
                String mc = pair.getKey();
                if (!mc.matches("[0-9]+\\.[0-9]+(?:\\.[0-9]+)?")) throw new IllegalArgumentException("Minecraft");
                JsonObject build = pair.getValue().getAsJsonObject();
                var loader = UpdateVersion.parse(text(build, "loader"));
                if (loader.channel() != UpdateVersion.Channel.STABLE || !loader.toString().equals(text(build, "loader"))) {
                    throw new IllegalArgumentException("Loader");
                }
                Long file = null;
                Instant apiVerifiedAt = null;
                if (!build.get("curseforge").isJsonNull()) {
                    var cf = build.getAsJsonObject("curseforge");
                    file = positive(cf, "fileId");
                    Instant verified = timestamp(cf, "verifiedAt");
                    String source = text(cf, "source");
                    if (!files.add(file) || verified.isAfter(generated) || !List.of("api", "manual").contains(source)) {
                        throw new IllegalArgumentException("CurseForge metadata");
                    }
                    if (source.equals("api")) apiVerifiedAt = verified;
                }
                builds.put(mc, new Build(loader, Math.toIntExact(positive(build, "java")), file, apiVerifiedAt));
            }
            if (builds.isEmpty()) throw new IllegalArgumentException("No builds");
            releases.add(new Release(version, tag, published, builds));
        }
        return new UpdateManifest(positive(root, "revision"), generated, releases);
    }

    private static String text(JsonObject object, String key) {
        JsonPrimitive value = object.getAsJsonPrimitive(key);
        if (!value.isString()) throw new IllegalArgumentException(key);
        return value.getAsString();
    }

    private static long positive(JsonObject object, String key) {
        JsonPrimitive value = object.getAsJsonPrimitive(key);
        if (!value.isNumber() || !value.getAsString().matches("[1-9][0-9]*")) throw new IllegalArgumentException(key);
        return Long.parseLong(value.getAsString());
    }
}
