package dev.skypocket.ui.widget;

import dev.skypocket.ui.Box;
import dev.skypocket.ui.LayoutEngine;
import dev.skypocket.ui.ScrollView;
import dev.skypocket.ui.Size;
import dev.skypocket.ui.Style;
import dev.skypocket.ui.input.WheelEvent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SwitchIndicatorTest {
    @Test void neutralRecordingUsesFinalValueWithoutStoppingLiveSlide() {
        var indicator = new SwitchIndicator();
        indicator.change(false, true, true, 0);
        assertEquals(0f, indicator.position(true, false, true, 0));
        assertEquals(1f, indicator.position(true, true, true, 35_000_000));
        assertEquals(0.75f, indicator.position(true, false, true, 70_000_000));
        assertEquals(1f, indicator.position(true, false, true, 140_000_000));
        assertFalse(indicator.animating(true));
    }

    @Test void reversalUsesCurrentProgressAndZeroMotionSnaps() {
        var indicator = new SwitchIndicator();
        indicator.change(true, false, true, 0);
        indicator.change(false, true, true, 70_000_000);
        assertEquals(0.25f, indicator.position(true, false, true, 70_000_000));
        assertEquals(0.8125f, indicator.position(true, false, true, 140_000_000));
        assertEquals(1f, indicator.position(true, false, false, 145_000_000));
        assertFalse(indicator.animating(true));
        indicator.change(true, false, false, 150_000_000);
        assertEquals(0f, indicator.position(false, false, true, 150_000_000));
    }

    @Test void wheelPositionsAreTransientUntilSettledOrInterrupted() {
        var view = new ScrollView(Style.builder().width(300).height(100).build(),
                new Box(Style.builder().height(600).build()), 53, false, WidgetPalette.DARK);
        LayoutEngine.layout(view, 300, 100, (s, w) -> Size.ZERO);
        assertTrue(view.onWheel(new WheelEvent(20, 20, -1, 0)));
        assertTrue(view.inMotion());
        view.advance(System.nanoTime() + 100_000_000L);
        assertFalse(view.inMotion());
        assertEquals(53, view.scrollY());
        view.onWheel(new WheelEvent(20, 20, -1, 0));
        view.scrollTo(12);
        assertFalse(view.inMotion());
        assertEquals(12, view.scrollY());
    }
}
