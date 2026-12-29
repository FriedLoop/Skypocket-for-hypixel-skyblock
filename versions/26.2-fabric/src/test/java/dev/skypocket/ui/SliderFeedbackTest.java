package dev.skypocket.ui;

import dev.skypocket.ui.input.*;
import dev.skypocket.ui.widget.Slider;
import dev.skypocket.ui.widget.WidgetPalette;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SliderFeedbackTest {
    private double value;
    private int count;
    private boolean accept = true;
    private final Slider slider = new Slider("Value", 0, 100, () -> value, x -> value = Math.round(x),
            "%.0f", 1, Style.builder().width(500).height(40).build(), WidgetPalette.DARK)
            .onStep(() -> { if (accept) count++; return accept; });

    SliderFeedbackTest() {
        ((UiElement) slider).bounds(new Rect(0, 0, 500, 40));
    }

    private PointerEvent at(float percent) { return new PointerEvent(216 + percent * 2, 20, 0, 0); }
    private void key(int code) { slider.onKeyDown(new KeyEvent(code, 0, 0, true)); }

    @Test void dragAccumulatesSnappedChangesAndStopsAtBounds() {
        slider.onPointerDown(at(0));
        slider.onPointerMove(at(.4f));
        slider.onPointerMove(at(1));
        assertEquals(0, count);
        slider.onPointerMove(at(2));
        assertEquals(1, count);
        slider.onPointerMove(at(1));
        slider.onPointerMove(at(0));
        assertEquals(2, count);
        slider.onPointerMove(at(105));
        slider.onPointerMove(at(120));
        slider.onPointerUp(at(120));
        assertEquals(3, count);
    }

    @Test void rejectedStepPreservesAnchorAndNewGestureResetsIt() {
        slider.onPointerDown(at(10));
        accept = false;
        slider.onPointerMove(at(20));
        accept = true;
        slider.onPointerMove(at(21));
        assertEquals(2, count);
        slider.onPointerMove(at(22));
        slider.onPointerUp(at(22));
        slider.onPointerDown(at(23));
        assertEquals(2, count);
        slider.onPointerMove(at(24));
        assertEquals(3, count);
    }

    @Test void singleKeyStepBypassesDistanceButClampedKeysStaySilent() {
        key(Keys.LEFT);
        assertEquals(0, count);
        key(Keys.RIGHT);
        assertEquals(1, count);
        key(Keys.LEFT);
        key(Keys.LEFT);
        assertEquals(2, count);
    }

    @Test void numericEditsOnlySignalEffectiveCommitOnce() {
        var box = new PointerEvent(450, 20, 0, 0);
        slider.onPointerDown(box);
        slider.onTextInput(new TextInputEvent("1"));
        assertEquals(0, count);
        key(Keys.ENTER);
        slider.onFocusChanged(false);
        assertEquals(1, count);
        slider.onPointerDown(box);
        key(Keys.ENTER);
        slider.onPointerDown(box);
        slider.onTextInput(new TextInputEvent("2"));
        key(Keys.ESCAPE);
        slider.onPointerDown(box);
        slider.onTextInput(new TextInputEvent(".."));
        key(Keys.ENTER);
        assertEquals(1, count);
        slider.onPointerDown(box);
        slider.onTextInput(new TextInputEvent("2"));
        slider.onFocusChanged(false);
        assertEquals(2, count);
    }
}
