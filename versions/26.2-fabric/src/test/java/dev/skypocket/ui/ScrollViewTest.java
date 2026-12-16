package dev.skypocket.ui;

import dev.skypocket.ui.widget.WidgetPalette;
import dev.skypocket.ui.input.WheelEvent;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Wheel-scroll animation semantics of {@link ScrollView}. */
class ScrollViewTest {
    private static final TextMeasurer MONO = (text, maxWidth) ->
            new Size(text.length() * 6f, 10f);

    private static ScrollView viewport() {
        Box content = new Box(Style.builder()
                .width(Dimension.points(100f))
                .height(Dimension.points(300f))
                .build());
        ScrollView scroll = new ScrollView(Style.builder()
                .width(Dimension.points(100f))
                .height(Dimension.points(100f))
                .build(), content, 46f, false, WidgetPalette.DARK);
        LayoutEngine.layout(scroll, 100f, 100f, MONO);
        return scroll;
    }

    @Test
    void wheelScrollAnimatesAndReachesTarget() {
        ScrollView scroll = viewport();
        // Negative delta scrolls toward the end (down).
        assertTrue(scroll.onWheel(new WheelEvent(0f, 0f, -1f, 0)),
                "wheel with room to move is consumed");
        assertEquals(0f, scroll.scrollY(), 0.001f,
                "visual position does not jump on the wheel event itself");

        long now = System.nanoTime();
        scroll.advance(now + 90_000_000L);
        assertEquals(46f, scroll.scrollY(), 0.001f,
                "after the full 90ms duration the position is the target");
    }

    @Test
    void wheelAccumulatesAndStopsAtLimit() {
        ScrollView scroll = viewport();
        assertTrue(scroll.onWheel(new WheelEvent(0f, 0f, -3f, 0)));
        long now = System.nanoTime();
        scroll.advance(now + 90_000_000L);
        assertEquals(138f, scroll.scrollY(), 0.001f, "three notches move 3 * 46px");

        // Push past the content end (max scroll = 300 - 100 = 200).
        assertTrue(scroll.onWheel(new WheelEvent(0f, 0f, -10f, 0)));
        scroll.advance(System.nanoTime() + 90_000_000L);
        assertEquals(200f, scroll.scrollY(), 0.001f, "clamped to maxScroll");

        assertFalse(scroll.onWheel(new WheelEvent(0f, 0f, -1f, 0)),
                "no room left to scroll, so the wheel is not consumed");
    }

    @Test
    void immediateScrollToCancelsAnimation() {
        ScrollView scroll = viewport();
        assertTrue(scroll.onWheel(new WheelEvent(0f, 0f, -1f, 0)));
        scroll.scrollTo(10f);
        assertEquals(10f, scroll.scrollY(), 0.001f, "scrollTo applies immediately");
        scroll.advance(System.nanoTime() + 90_000_000L);
        assertEquals(10f, scroll.scrollY(), 0.001f, "the cancelled animation does not resume");
    }

    @Test
    void refreshDoesNotCancelRunningAnimation() {
        ScrollView scroll = viewport();
        assertTrue(scroll.onWheel(new WheelEvent(0f, 0f, -1f, 0)));
        // The layout pass calls refresh every frame; with an unchanged limit it must not stop the
        // in-flight animation.
        scroll.refresh();
        scroll.advance(System.nanoTime() + 90_000_000L);
        assertEquals(46f, scroll.scrollY(), 0.001f, "animation completed after refresh");
    }

    @Test
    void refreshClampsWhenContentShrinks() {
        ScrollView scroll = viewport();
        scroll.scrollTo(150f);
        Box content = scroll.content();
        content.style(Style.builder().from(content.style())
                .height(Dimension.points(120f)).build());
        LayoutEngine.layout(scroll, 100f, 100f, MONO);
        scroll.refresh();
        assertEquals(20f, scroll.scrollY(), 0.001f,
                "shrunk content clamps the position to the new max (120 - 100)");
    }
}
