package dev.skypocket.hud.editor;

import dev.skypocket.gui.Category;
import dev.skypocket.gui.Module;
import dev.skypocket.gui.setting.ColorSetting;
import dev.skypocket.gui.setting.DropdownSetting;
import dev.skypocket.ui.input.Keys;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HudSettingsCardTest {
    @Test void escapeDismissesOnlyThePickerAndLeavesTheCardInteractive() {
        var card = new HudSettingsCard();
        var module = new Module("test", "Test", Category.HUD, () -> true, v -> {},
                List.of(new ColorSetting("Color", () -> -1, v -> {})));
        card.open("Test", module, "HUD", 10, 16, 30, 800, 450);
        for (int attempt = 0; attempt < 2; attempt++) {
            // First setting below the title and section header.
            assertTrue(card.mouseClicked(125, 94, 0, 0));
            assertTrue(card.mouseReleased(125, 94, 0, 0));
            assertTrue(card.keyPressed(Keys.ESCAPE, false, false));
            assertTrue(card.isOpen());
            assertFalse(card.keyPressed(Keys.ESCAPE, false, false));
        }
    }

    @Test void dropdownCanBeReopenedAfterEscapeAndTitleDrag() {
        var card = new HudSettingsCard();
        var module = new Module("test", "Test", Category.HUD, () -> true, v -> {},
                List.of(new DropdownSetting("Mode", () -> List.of("A", "B"), () -> "A", v -> {})));
        card.open("Test", module, "HUD", 10, 16, 30, 800, 450);
        assertTrue(card.mouseMoved(125, 94));
        assertFalse(card.mouseMoved(799, 449));
        card.mouseClicked(125, 94, 0, 0);
        card.mouseReleased(125, 94, 0, 0);
        assertTrue(card.keyPressed(Keys.ESCAPE, false, false));
        card.mouseClicked(100, 35, 0, 0);
        card.mouseDragged(200, 135);
        card.mouseReleased(200, 135, 0, 0);
        assertFalse(card.inside(125, 94));
        card.mouseClicked(225, 194, 0, 0);
        card.mouseReleased(225, 194, 0, 0);
        assertTrue(card.keyPressed(Keys.ESCAPE, false, false));
    }

    @Test void shortPageUsesTheFullCardAndCanShrinkToTheWindow() {
        var card = new HudSettingsCard();
        var module = new Module("test", "Test", Category.HUD, () -> true, v -> {},
                List.of(new ColorSetting("Color", () -> -1, v -> {})));
        card.open("Test", module, "HUD", 10, 16, 30, 800, 450);
        assertTrue(card.inside(419, 309));
        assertFalse(card.inside(421, 309));
        assertFalse(card.inside(419, 311));
        card.open("Test", module, "HUD", 10, 16, 30, 320, 240);
        assertTrue(card.inside(8, 8));
        assertTrue(card.inside(311, 231));
        assertFalse(card.inside(313, 232));
        assertFalse(card.keyPressed(Keys.ESCAPE, false, false));
    }
}
