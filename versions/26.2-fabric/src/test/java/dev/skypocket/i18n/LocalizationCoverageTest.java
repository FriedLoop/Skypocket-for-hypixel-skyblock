package dev.skypocket.i18n;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Every literal {@code Localization.tr/auto("key")} in the main source has an English entry. */
class LocalizationCoverageTest {
    private static final Pattern ENTRY = Pattern.compile("EN\\.put\\(\"((?:[^\"\\\\]|\\\\.)*)\"");
    private static final Pattern CALL =
            Pattern.compile("Localization\\.(?:tr|auto)\\(\"((?:[^\"\\\\]|\\\\.)*)\"\\)");

    @Test
    void everyLiteralLocalizationKeyIsTranslated() throws IOException {
        Path local = Path.of("src/main/java/dev/skypocket");
        Path sibling = Path.of("..", "26.2-fabric", "src", "main", "java", "dev", "skypocket");
        Path sourceRoot = Files.isDirectory(local) ? local : sibling;
        assertTrue(Files.isDirectory(sourceRoot), "source tree not found: " + sourceRoot.toAbsolutePath());

        String localization = Files.readString(sourceRoot.resolve("i18n/Localization.java"));
        Set<String> keys = new HashSet<>();
        Matcher entry = ENTRY.matcher(localization);
        while (entry.find()) {
            keys.add(unescape(entry.group(1)));
        }
        assertTrue(keys.size() > 100, "expected the English table to be loaded");

        List<Path> sources;
        try (Stream<Path> stream = Files.walk(sourceRoot)) {
            sources = stream.filter(p -> p.toString().endsWith(".java")).toList();
        }
        for (Path source : sources) {
            if (source.getFileName().toString().equals("Localization.java")) {
                continue;
            }
            Matcher call = CALL.matcher(Files.readString(source));
            while (call.find()) {
                String key = unescape(call.group(1));
                assertTrue(keys.contains(key),
                        sourceRoot.relativize(source) + " calls missing EN key '" + key + "'");
            }
        }
    }

    private static String unescape(String value) {
        return value.replace("\\\"", "\"").replace("\\\\", "\\");
    }
}
