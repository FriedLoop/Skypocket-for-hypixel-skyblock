package dev.skypocket.architecture;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Cheap source guards for constraints that a compiler does not enforce. */
class SourceHygieneTest {

    @Test
    void mainSourcesHaveNoHardcodedDarkPalette() throws IOException {
        for (Path file : javaSources("src/main/java/dev/skypocket")) {
            assertFalse(Files.readString(file).contains("WidgetPalette.DARK"),
                    "widgets must receive an explicit palette: " + file);
        }
    }

    @Test
    void noDuplicateImports() throws IOException {
        for (Path file : javaSources("src/main/java/dev/skypocket")) {
            assertNoDuplicateImports(file);
        }
        for (Path file : javaSources("src/test/java/dev/skypocket")) {
            assertNoDuplicateImports(file);
        }
    }

    @Test
    void devTestScreenStaysOutOfMainSources() throws IOException {
        for (Path file : javaSources("src/main/java/dev/skypocket")) {
            assertFalse(Files.readString(file).contains("DevUiTestScreen"),
                    "dev-only test screen leaked into main sources: " + file);
        }
    }

    @Test
    void scaledHudSettingsCardPassesItsPoseScaleToPageCache() throws IOException {
        Path root = sourceRoot("src/main/java/dev/skypocket");
        String source = Files.readString(root.resolve("hud/editor/HudSettingsCard.java"));
        assertTrue(source.contains("page.draw(graphics, CONTENT_SCALE, CONTENT_SCALE, false)"),
                "HUD settings card must pass its outer pose scale to the page cache");
        assertFalse(source.contains("page.draw(graphics, 1f, 1f, false)"),
                "HUD settings card must not draw the scaled page as if it were 1:1");
    }

    private static void assertNoDuplicateImports(Path file) throws IOException {
        Set<String> seen = new HashSet<>();
        for (String line : Files.readAllLines(file)) {
            String trimmed = line.trim();
            if (trimmed.startsWith("import ")) {
                assertTrue(seen.add(trimmed), "duplicate import in " + file + ": " + trimmed);
            }
        }
    }

    private static List<Path> javaSources(String relative) throws IOException {
        try (Stream<Path> stream = Files.walk(sourceRoot(relative))) {
            return stream.filter(p -> p.toString().endsWith(".java")).toList();
        }
    }

    private static Path sourceRoot(String relative) {
        Path local = Path.of(relative);
        Path sibling = Path.of("..", "26.2-fabric", relative);
        Path root = Files.isDirectory(local) ? local : sibling;
        assertTrue(Files.isDirectory(root), "source tree not found: " + root.toAbsolutePath());
        return root;
    }
}
