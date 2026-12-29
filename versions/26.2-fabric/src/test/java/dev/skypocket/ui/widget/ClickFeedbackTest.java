package dev.skypocket.ui.widget;

import dev.skypocket.ui.Style;
import dev.skypocket.ui.input.KeyEvent;
import dev.skypocket.ui.input.Keys;
import org.junit.jupiter.api.Test;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ClickFeedbackTest {
    private static final Style STYLE = Style.builder().width(400).height(40).build();
    private static final WidgetPalette COLORS = WidgetPalette.DARK;
    private int count;

    private void key(Control control, int key) {
        control.onKeyDown(new KeyEvent(key, 0, 0, true));
    }

    @Test void dropdownOpeningAndNewSelectionCountButRepeatedAndCancelledChoicesDoNot() {
        int[] value = {0};
        var menu = new Dropdown("Choice", List.of("A", "B"), () -> value[0], i -> value[0] = i, STYLE, COLORS);
        menu.clickFeedback(() -> count++);
        key(menu, Keys.ENTER);
        assertEquals(1, count);
        key((Button) menu.popup().children().getLast().children().getFirst(), Keys.SPACE);
        assertEquals(1, count);
        key(menu, Keys.SPACE);
        key((Button) menu.popup().children().getLast().children().getLast(), Keys.ENTER);
        assertEquals(3, count);
        key(menu, Keys.ENTER);
        key(menu, Keys.ESCAPE);
        assertEquals(4, count);
    }

    @Test void rejectedSwitchAndDisabledButtonsAreSilent() {
        var toggle = new Switch("Rejected", () -> false, v -> {}, STYLE, COLORS);
        toggle.clickFeedback(() -> count++);
        key(toggle, Keys.SPACE);
        var button = new Button("Disabled", () -> {}, STYLE, COLORS);
        button.clickFeedback(() -> count++);
        button.enabled(false);
        key(button, Keys.ENTER);
        assertEquals(0, count);
    }

    @Test void segmentedSignalsOnceAtTargetChangeNotAnimationCompletion() {
        var choice = new Segmented(List.of("A", "B"), () -> 0, i -> {}, STYLE, COLORS);
        choice.clickFeedback(() -> count++);
        key(choice, Keys.LEFT);
        assertEquals(0, count);
        key(choice, Keys.RIGHT);
        key(choice, Keys.RIGHT);
        assertEquals(1, count);
    }

    @Test void colorOpeningCountsButDismissalDoesNot() {
        var field = new ColorField("Color", () -> -1, v -> {}, "Close", STYLE, COLORS);
        field.clickFeedback(() -> count++);
        key(field, Keys.ENTER);
        key(field, Keys.ESCAPE);
        assertEquals(1, count);
    }
}
