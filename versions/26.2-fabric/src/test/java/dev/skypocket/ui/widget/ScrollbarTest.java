package dev.skypocket.ui.widget;

import dev.skypocket.ui.Box;
import dev.skypocket.ui.Dimension;
import dev.skypocket.ui.LayoutEngine;
import dev.skypocket.ui.Rect;
import dev.skypocket.ui.ScrollView;
import dev.skypocket.ui.Size;
import dev.skypocket.ui.Style;
import dev.skypocket.ui.TextMeasurer;
import dev.skypocket.ui.UiPainter;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Scrollbar geometry, end indicators, and hover/overlay painting semantics. */
class ScrollbarTest {
    private static final TextMeasurer MONO = (text, maxWidth) ->
            new Size(text.length() * 6f, 10f);

    private static ScrollView viewport(boolean internalScrollbar) {
        Box content = new Box(Style.builder()
                .width(Dimension.points(100f))
                .height(Dimension.points(400f))
                .build());
        ScrollView scroll = new ScrollView(Style.builder()
                .width(Dimension.points(100f))
                .height(Dimension.points(200f))
                .build(), content, 46f, internalScrollbar, WidgetPalette.DARK);
        LayoutEngine.layout(scroll, 100f, 200f, MONO);
        return scroll;
    }

    private record Fill(Rect rect, float radius, int color) {
    }

    private static final class RecordingPainter implements UiPainter {
        final List<Fill> fills = new ArrayList<>();

        @Override
        public void fill(Rect rect, int color) {
            fills.add(new Fill(rect, 0f, color));
        }

        @Override
        public void fillRounded(Rect rect, float radius, int color) {
            fills.add(new Fill(rect, radius, color));
        }

        @Override
        public void outline(Rect rect, int color) {
        }

        @Override
        public void text(String text, float x, float y, int color) {
        }

        @Override
        public float textWidth(String text) {
            return 0f;
        }

        @Override
        public float lineHeight() {
            return 10f;
        }

        @Override
        public void pushClip(Rect rect) {
        }

        @Override
        public void popClip() {
        }
    }

    @Test
    void scrollbarIsInsetFromTheViewportEdge() {
        ScrollView scroll = viewport(true);
        Scrollbar bar = scroll.scrollbar();
        assertTrue(bar.bounds().right() < scroll.bounds().right(),
                "the internal scrollbar must not sit flush against the clipped panel edge");
        assertTrue(bar.bounds().x() > scroll.bounds().x());
    }

    @Test
    void indicatorsSitAtTopAndBottomOutsideTheTrack() {
        ScrollView scroll = viewport(true);
        Scrollbar bar = scroll.scrollbar();
        List<Rect> icons = new ArrayList<>();
        List<Boolean> ups = new ArrayList<>();
        Scrollbar.endIconPainter((painter, box, up, color) -> {
            icons.add(box);
            ups.add(up);
        });
        try {
            RecordingPainter painter = new RecordingPainter();
            bar.paint(painter);
            assertEquals(2, icons.size(), "one chevron at each end");
            assertTrue(ups.get(0), "top icon is chevron-up");
            assertFalse(ups.get(1), "bottom icon is chevron-down");
            Rect track = painter.fills.get(0).rect();
            assertTrue(icons.get(0).bottom() <= track.y(), "top icon sits above the track");
            assertTrue(icons.get(1).y() >= track.bottom(), "bottom icon sits below the track");
            assertEquals(2, painter.fills.size(), "track + thumb, no extra fills");
        } finally {
            Scrollbar.endIconPainter(null);
        }
    }

    @Test
    void hoverHighlightsOnlyTheThumbInTheOverlayPass() {
        ScrollView scroll = viewport(true);
        Scrollbar bar = scroll.scrollbar();
        bar.onHoverChanged(true);
        int trackColor = WidgetPalette.DARK.scrollbarTrack();
        int highlight = WidgetPalette.DARK.description();
        assertTrue(highlight != WidgetPalette.DARK.scrollbarThumb());

        // Live paint: track once, thumb highlighted.
        RecordingPainter live = new RecordingPainter();
        bar.paint(live);
        assertEquals(2, live.fills.size());
        assertEquals(trackColor, live.fills.get(0).color());
        assertEquals(highlight, live.fills.get(1).color());

        // Cached-page dynamic pass: only the thumb, so the translucent track is not blended twice.
        Control.overlayPaint(true);
        try {
            RecordingPainter overlay = new RecordingPainter();
            bar.paint(overlay);
            assertEquals(1, overlay.fills.size());
            assertEquals(highlight, overlay.fills.get(0).color());
        } finally {
            Control.overlayPaint(false);
        }

        // Static bake: hover suppressed, base thumb colour.
        Control.neutralPaint(true);
        try {
            RecordingPainter baked = new RecordingPainter();
            bar.paint(baked);
            assertEquals(WidgetPalette.DARK.scrollbarThumb(), baked.fills.get(1).color());
        } finally {
            Control.neutralPaint(false);
        }
    }
}
