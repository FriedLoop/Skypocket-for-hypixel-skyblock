package dev.skypocket.update;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static dev.skypocket.update.UpdateManifest.*;
import static dev.skypocket.update.UpdateResolver.*;
import static dev.skypocket.update.UpdateResolver.Platform.*;
import static dev.skypocket.update.UpdateResolver.Status.*;
import static dev.skypocket.update.UpdateVersion.Channel.*;
import static dev.skypocket.update.UpdateVersion.parse;
import static org.junit.jupiter.api.Assertions.*;

class UpdateResolverTest {
    private static final Instant START = Instant.parse("2027-01-01T00:00:00Z");
    private static final Instant END = START.plusSeconds(43200);
    private static final Environment ENV = new Environment(parse("0.6.0"), "26.2", parse("0.19.3"), 25);

    private static String fixture() throws IOException {
        try (var stream = UpdateResolverTest.class.getResourceAsStream("/update-fixture.json")) {
            return new String(java.util.Objects.requireNonNull(stream).readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static Release release(String version, long age, Long file) {
        return new Release(parse(version), "v" + version, START.minusSeconds(age),
                Map.of("26.2", new Build(ENV.loader(), 25, file)));
    }

    private static Result select(Platform platform, Instant now, Release... releases) {
        return resolve(new UpdateManifest(1, START, List.of(releases)), ENV,
                new Preferences(STABLE, platform, null), now);
    }

    @Test void versionsAreNumericAndStrict() {
        var versions = List.of("0.6.1-alpha.11", "0.6.1-beta.2", "0.6.1-beta.10", "0.6.1", "0.7.0-alpha.1", "0.10.0");
        for (int i = 1; i < versions.size(); i++)
            assertTrue(parse(versions.get(i - 1)).compareTo(parse(versions.get(i))) < 0);
        assertEquals(parse("0.6.0"), parse("v0.6.0"));
        for (var s : List.of("0.6", "0.6.1-beta", "0.6.1-rc.1", "0.6.1+dev", "01.2.3", "vv1.0.0"))
            assertThrows(IllegalArgumentException.class, () -> parse(s));
    }

    @Test void channelsIncludeMoreStableBuilds() {
        var entries = List.of(release("0.7.0-beta.1", 0, null), release("0.6.1", 0, null), release("0.8.0-alpha.2", 0, null));
        for (var channel : UpdateVersion.Channel.values()) {
            Result result = resolve(new UpdateManifest(1, START, entries), ENV, new Preferences(channel, GITHUB, null), START);
            assertEquals(channel, result.recommended().release().version().channel());
        }
        assertTrue(ALPHA.accepts(BETA) && ALPHA.accepts(STABLE) && BETA.accepts(STABLE));
    }

    @Test void autoUsesPublicationTimeToTheNanosecond() {
        Release r = release("0.6.1", 0, null);
        Result waiting = select(AUTO, END.minusNanos(1), r);
        assertEquals(WAITING, waiting.status());
        assertEquals(END, waiting.nextDeadline());
        assertNull(waiting.recommended());
        assertEquals(GITHUB, select(AUTO, END, r).destination());
        assertEquals(CURSEFORGE, select(AUTO, END, release("0.6.1", 0, 3L)).destination());
    }

    @Test void platformsAndGameVersionsAreIndependent() throws IOException {
        var manifest = UpdateManifest.parse(fixture(), START);
        var other = new Environment(ENV.installed(), "26.3", ENV.loader(), 25);
        var auto = new Preferences(STABLE, AUTO, null);
        assertEquals(WAITING, resolve(manifest, ENV, auto, START).status());
        assertEquals(123L, resolve(manifest, other, auto, START).recommended().build().curseforgeFileId());
        assertEquals(GITHUB, resolve(manifest, other, new Preferences(STABLE, GITHUB, null), START).destination());
        var pending = select(CURSEFORGE, END.plusSeconds(1), manifest.releases().getFirst());
        assertEquals(WAITING, pending.status());
        assertNull(pending.nextDeadline());
    }

    @Test void keepOlderCandidateWhileNewerWaits() {
        Release old = release("0.6.1", 100, 4L);
        Release middle = release("0.6.2", 60, null);
        Release newest = release("0.6.3", 0, null);
        Result result = select(AUTO, START, middle, old, newest);
        assertEquals(old, result.recommended().release());
        assertEquals(newest, result.pending().release());
        assertEquals(END.minusSeconds(60), result.nextDeadline());
        assertEquals(newest, select(AUTO, END, old, newest).recommended().release());
        assertEquals(old, select(CURSEFORGE, END, old, newest).recommended().release());
    }

    @Test void incompatibleDoesNotMaskUsableBuild() {
        var old = release("0.6.1", 0, null);
        for (var build : List.of(new Build(parse("0.20.0"), 25, null), new Build(ENV.loader(), 26, null))) {
            var r = new Release(parse("0.6.2"), "v0.6.2", START, Map.of("26.2", build));
            assertEquals(INCOMPATIBLE, select(GITHUB, START, r).status());
            assertEquals(old, select(GITHUB, START, r, old).recommended().release());
            assertEquals(NO_BUILD, select(GITHUB, START, new Release(r.version(), r.githubTag(), START, Map.of("26.3", build))).status());
        }
    }

    @Test void noDowngradeOrReminderForIgnoredVersion() {
        assertEquals(AHEAD, select(GITHUB, START, release("0.5.0", 0, null)).status());
        assertEquals(CURRENT, select(GITHUB, START, release("0.6.0", 0, null)).status());
        var prefs = new Preferences(STABLE, GITHUB, parse("0.6.2"));
        var data = new UpdateManifest(2, START, List.of(release("0.6.1", 0, null), release("0.6.2", 0, null)));
        assertEquals(IGNORED, resolve(data, ENV, prefs, START).status());
    }

    @Test void unverifiedAfter48HoursRequiresFreshConfirmationOnlyForApi() throws IOException {
        var later = START.plusSeconds(48 * 3600 + 1);
        var data = UpdateManifest.parse(fixture(), START);
        var env = new Environment(ENV.installed(), "26.3", ENV.loader(), 25);
        var prefs = new Preferences(STABLE, AUTO, null);
        assertEquals(CURSEFORGE, resolve(data, env, prefs, later.minusSeconds(1)).destination());
        assertEquals(GITHUB, resolve(data, env, prefs, later).destination());
        var manual = UpdateManifest.parse(fixture().replace("api", "manual"), later);
        assertEquals(CURSEFORGE, resolve(manual, env, prefs, later).destination());
    }

    @Test void rejectDuplicateDecodedKeysAtEveryDepthAndExcessiveNesting() throws IOException {
        String s = fixture();
        for (String bad : List.of(
                s.replace("\"revision\":", "\"revi\\u0073ion\": 8, \"revision\":"),
                s.replace("\"26.3\":", "\"26.3\":{}, \"26.3\":"),
                s.replace("\"fileId\":", "\"fileId\":1, \"fileId\":"),
                s.replace("\"schemaVersion\":", "\"extra\":[{\"x\":null,\"x\":1}],\"schemaVersion\":"),
                s.replace("\"revision\":", "\"deep\":" + "[".repeat(64) + "]".repeat(64) + ",\"revision\":"),
                s + "{}", s + "true")) {
            assertNotEquals(s, bad);
            assertThrows(IllegalArgumentException.class, () -> UpdateManifest.parse(bad, START));
        }
        assertEquals(7, UpdateManifest.parse(s.replace("\"revision\":", "\"extra\":[true,null],\"revision\":"), START).revision());
    }

    @Test void timestampsMustBeDisplayableAndRespectClockSkew() throws IOException {
        String s = fixture();
        for (String key : List.of("publishedAt", "verifiedAt", "generatedAt")) {
            String field = "\"" + key + "\":";
            for (var invalid : List.of(Instant.MIN, Instant.MAX, Instant.EPOCH.minusNanos(1))) {
                String bad = s.replaceFirst(field + "\\s*\"[^\"]+\"", field + "\"" + invalid + "\"");
                assertNotEquals(s, bad);
                assertThrows(IllegalArgumentException.class, () -> UpdateManifest.parse(bad, START));
            }
        }
        assertDoesNotThrow(() -> UpdateManifest.parse(s, START.minusSeconds(300)));
        assertThrows(IllegalArgumentException.class, () -> UpdateManifest.parse(s, START.minusSeconds(300).minusNanos(1)));
    }

    @Test void rejectMalformedManifests() throws IOException {
        String s = fixture();
        String entries = s.substring(s.indexOf('[') + 1, s.lastIndexOf(']'));
        for (String bad : List.of(s.replace("stable", "alpha"), s.replace("v0.6.1", "v0.6.2"),
                s.replace(":123", ":0"), s.replace(":25", ":\"25\""), s.replace("api", "unverified"),
                s.replace(entries, entries + "," + entries), " ".repeat(262145), "{}", "null"))
            assertThrows(IllegalArgumentException.class, () -> UpdateManifest.parse(bad, START));
        assertThrows(IllegalArgumentException.class, () -> UpdateManifest.parse(s, START.minusSeconds(301)));
    }
}
