package dev.skypocket.hud.editor;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The HUD position editor's right-click settings popup is part of its input contract. The editor
 * now routes pointer events through a kernel {@code Layer}, so guard the explicit right-button
 * branch against a regression back to left-only handling.
 */
class HudPositionEditorRightClickTest {

    @Test
    void rightClickOpensSettingsCardAndLeftClickOutsideDismissesIt() throws IOException {
        Path local = Path.of("src/main/java/dev/skypocket");
        Path sibling = Path.of("..", "26.2-fabric", "src", "main", "java", "dev", "skypocket");
        Path sourceRoot = Files.isDirectory(local) ? local : sibling;
        assertTrue(Files.isDirectory(sourceRoot), "source tree not found: " + sourceRoot.toAbsolutePath());

        String source = Files.readString(sourceRoot.resolve("hud/editor/HudPositionEditorScreen.java"));
        int right = source.indexOf("button == PointerEvent.RIGHT");
        int open = source.indexOf("openSettingsCard(best, best.moduleId())", right);
        assertTrue(right >= 0, "editor must test the mapped right button");
        assertTrue(open > right && open - right < 600,
                "mapped right click must open the selected element's settings card");
        assertTrue(source.contains("button == PointerEvent.LEFT && settingsCard.isOpen()"),
                "left click away from the card must still dismiss it");
        assertFalse(source.contains("MouseButtons.isRight"),
                "editor must use the kernel button constant, not a platform button helper");
    }
}
