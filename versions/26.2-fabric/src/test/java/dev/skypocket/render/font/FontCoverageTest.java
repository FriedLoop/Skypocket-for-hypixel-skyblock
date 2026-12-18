package dev.skypocket.render.font;

import com.sun.source.tree.CompilationUnitTree;
import com.sun.source.tree.LiteralTree;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TreeScanner;
import com.sun.source.util.Trees;
import org.junit.jupiter.api.Test;

import javax.tools.ToolProvider;
import java.awt.Font;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FontCoverageTest {
    @Test
    void bundledFontsCoverInterfaceText() throws Exception {
        Font noto = load("assets/skypocket/font/notosanssc.ttf");
        var faces = new EnumMap<FontWeight, Font>(FontWeight.class);
        for (FontWeight weight : FontWeight.values()) {
            faces.put(weight, load(weight.asset));
        }

        Map<Integer, String> characters = interfaceCharacters();
        assertTrue(characters.containsKey((int) '矿') && characters.containsKey((int) 'A'),
                "Expected both Chinese and English interface literals");
        var missing = new StringBuilder();
        characters.forEach((cp, location) -> {
            // AtlasText falls back from the requested weight directly to Noto.
            if (noto.canDisplay(cp)) return;
            faces.forEach((weight, font) -> {
                if (!font.canDisplay(cp)) {
                    missing.append("%s U+%04X '%c' missing from %s and Noto Sans SC%n"
                            .formatted(location, cp, cp, weight));
                }
            });
        });
        assertTrue(missing.isEmpty(), missing::toString);
    }

    private static Font load(String asset) throws Exception {
        try (var input = FontCoverageTest.class.getResourceAsStream("/" + asset)) {
            assertNotNull(input, "Missing bundled font: " + asset);
            return Font.createFont(Font.TRUETYPE_FONT, input);
        }
    }

    // Parse Java literals so comments are ignored and escapes are decoded. Server message
    // patterns outside the interface packages may contain resource-pack-only symbols.
    private static Map<Integer, String> interfaceCharacters() throws Exception {
        Path root = Path.of("../26.2-fabric/src/main/java/dev/skypocket").toAbsolutePath().normalize();
        List<Path> sources;
        try (var paths = Files.walk(root)) {
            sources = paths.filter(p -> p.toString().endsWith(".java")).sorted().toList();
        }
        var characters = new LinkedHashMap<Integer, String>();
        var compiler = ToolProvider.getSystemJavaCompiler();
        try (var files = compiler.getStandardFileManager(null, null, StandardCharsets.UTF_8)) {
            var task = (JavacTask) compiler.getTask(null, files, null, List.of("-proc:none"),
                    null, files.getJavaFileObjectsFromPaths(sources));
            var positions = Trees.instance(task).getSourcePositions();
            for (CompilationUnitTree unit : task.parse()) {
                Path path = root.relativize(Path.of(unit.getSourceFile().toUri()));
                boolean display = switch (path.getName(0).toString()) {
                    case "i18n", "feature", "gui", "hud", "ui" -> true;
                    default -> false;
                };
                new TreeScanner<Void, Void>() {
                    @Override
                    public Void visitLiteral(LiteralTree node, Void unused) {
                        Object value = node.getValue();
                        if (!(value instanceof String || value instanceof Character)) return null;
                        String text = value.toString();
                        text.codePoints().filter(cp -> !Character.isISOControl(cp))
                                .filter(cp -> display || Character.isIdeographic(cp))
                                .forEach(cp -> {
                                    // Existing classic defense icon is absent from all bundled faces.
                                    if (cp == '❈' && text.equals("❈ ")
                                            && path.equals(Path.of("hud/StatTextHudElement.java"))) return;
                                    characters.computeIfAbsent(cp, key -> path + ":" + unit.getLineMap()
                                            .getLineNumber(positions.getStartPosition(unit, node)));
                                });
                        return null;
                    }
                }.scan(unit, null);
            }
        }
        return characters;
    }
}
