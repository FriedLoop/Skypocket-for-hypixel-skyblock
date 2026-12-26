package dev.skypocket.ui.widget;

import dev.skypocket.ui.*;
import dev.skypocket.ui.input.InputRouter;
import dev.skypocket.ui.input.PointerEvent;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SettingHoverTest {
    private static final WidgetPalette COLORS = WidgetPalette.DARK;
    private static final Style STYLE = Style.builder().width(400f).height(40f).build();

    private record Label(String value, float x, float y, int color, TextWeight weight) {}

    private static class Recorder implements UiPainter {
        final List<Integer> fills = new ArrayList<>();
        final List<Integer> fillLayers = new ArrayList<>();
        final List<Label> labels = new ArrayList<>();
        int layer;
        @Override public void nextLayer() { layer++; }
        public void fill(Rect rect, int color) {
            fills.add(color);
            fillLayers.add(layer);
        }
        public void outline(Rect rect, int color) {}
        public void text(String text, float x, float y, int color) {
            labels.add(new Label(text, x, y, color, TextWeight.MEDIUM));
        }
        public void textWeighted(String text, float x, float y, int color, float scale, TextWeight weight) {
            labels.add(new Label(text, x, y, color, weight));
        }
        public float textWidth(String text) { return text.length() * 8f; }
        public float lineHeight() { return 18f; }
        public void pushClip(Rect rect) {}
        public void popClip() {}
    }

    private List<Integer> fills(Control widget) {
        Recorder p = new Recorder();
        widget.paint(p);
        return p.fills;
    }

    @Test void actionHighlightPrecedesTheButtonInBothLivePassesButNeverSplitsTheBake() {
        Button button = new Button("Restore", () -> {}, Style.builder()
                .position(Style.Position.ABSOLUTE).right(0f).top(4f).width(90f).height(32f).build(), COLORS);
        var row = new ActionRow(() -> "Reset to Defaults", button, STYLE, COLORS);
        LayoutEngine.layout(row, 400, 40, (text, width) -> new Size(10, 18));
        var input = new InputRouter(row);
        for (int x : new int[]{15, 380}) {
            input.pointerMove(PointerEvent.move(x, 15, 0));
            try {
                Control.neutralPaint(true);
                var bake = new Recorder();
                row.paint(bake);
                button.paint(bake);
                assertEquals(List.of(0), bake.fillLayers);
                Control.neutralPaint(false);
                for (boolean overlay : new boolean[]{false, true}) {
                    Control.overlayPaint(overlay);
                    var live = new Recorder();
                    row.paint(live);
                    button.paint(live);
                    assertEquals(List.of(COLORS.background(), x == 15 ? COLORS.field() : COLORS.hover()), live.fills);
                    assertEquals(List.of(0, 1), live.fillLayers);
                    assertEquals(bake.labels, live.labels);
                }
            } finally {
                Control.neutralPaint(false);
                Control.overlayPaint(false);
            }
        }
    }

    @Test void hoverPreservesLabelMetricsAndBrightensMutedText() {
        for (String name : List.of("Phase Marker Color", "标记颜色")) {
            var field = new ColorField(name, () -> -1, v -> {}, "Close", STYLE, COLORS).flat(true);
            var toggle = new Switch(name, () -> false, v -> {}, STYLE, COLORS).flat(true);
            for (Control control : List.of(field, toggle)) {
                LayoutEngine.layout(control, 400, 40, (text, width) -> new Size(10, 18));
                var idle = new Recorder();
                control.paint(idle);
                var label = idle.labels.getFirst();
                assertEquals(control == toggle ? COLORS.muted() : COLORS.text(), label.color());
                assertEquals(TextWeight.MEDIUM, label.weight());
                control.onHoverChanged(true);
                var live = new Recorder();
                control.paint(live);
                assertEquals(new Label(name, label.x(), label.y(), COLORS.text(), TextWeight.MEDIUM),
                        live.labels.getFirst());
                assertEquals(COLORS.background(), live.fills.getFirst());
            }
        }
    }

    @Test void settingsHighlightTheWholeRowOnlyInLivePaint() {
        for (Control row : List.of(new Dropdown("Mode", List.of("One"), () -> 0, i -> {}, STYLE, COLORS),
                new TextField("", "Name", STYLE, COLORS).labelOutside(true),
                new Switch("Enabled", () -> true, v -> {}, STYLE, COLORS).flat(true))) {
            LayoutEngine.layout(row, 400, 40, (text, width) -> new Size(10, 18));
            row.onHoverChanged(true);
            assertEquals(COLORS.background(), fills(row).getFirst(), row.getClass().getName());
            try {
                Control.neutralPaint(true);
                assertFalse(fills(row).contains(COLORS.background()));
            } finally {
                Control.neutralPaint(false);
            }
        }
    }

    @Test void actionRowHighlightsOverLabelAndButtonButOnlyButtonRuns() {
        int[] calls = {0};
        Button button = new Button("Reset", () -> calls[0]++, Style.builder()
                .position(Style.Position.ABSOLUTE).right(0f).width(80f).height(40f).build(), COLORS);
        var row = new ActionRow(() -> "Defaults", button, STYLE, COLORS);
        LayoutEngine.layout(row, 400, 40, (text, width) -> new Size(10, 18));
        var input = new InputRouter(row);
        for (int x : new int[]{15, 230, 380}) {
            var point = new PointerEvent(x, 15, 0, 0);
            input.pointerMove(point);
            assertTrue(PaintPass.collectDynamic(row).contains(row));
            input.pointerDown(point);
            input.pointerUp(point);
            assertEquals(x == 380 ? 1 : 0, calls[0]);
        }
        input.pointerMove(PointerEvent.move(-1, -1, 0));
        assertFalse(PaintPass.collectDynamic(row).contains(row));
    }

    @Test void statusRowIsLiveAndDisabledButtonRejectsMouseAndKeyboard() {
        int[] calls = {0};
        boolean[] enabled = {false};
        Button button = new Button(() -> enabled[0] ? "Check" : "Wait", () -> calls[0]++, Style.builder()
                .position(Style.Position.ABSOLUTE).right(0f).width(80f).height(40f).build(), COLORS)
                .enabledWhen(() -> enabled[0]);
        var row = new ActionRow(() -> "Updates", () -> "Status", button, STYLE, COLORS);
        LayoutEngine.layout(row, 400, 40, (text, width) -> new Size(10, 18));
        assertTrue(PaintPass.collectDynamic(row).contains(row));
        try {
            Control.neutralPaint(true);
            assertTrue(row.skipBake());
        } finally {
            Control.neutralPaint(false);
        }
        var input = new InputRouter(row);
        var point = new PointerEvent(380, 15, 0, 0);
        for (boolean ready : new boolean[]{false, true}) {
            enabled[0] = ready;
            assertEquals(ready, button.focusable());
            input.pointerDown(point);
            input.pointerUp(point);
            button.onKeyDown(new dev.skypocket.ui.input.KeyEvent(257, 0, 0, true));
            assertEquals(ready ? 2 : 0, calls[0]);
            var painter = new Recorder();
            row.paint(painter);
            button.paint(painter);
            assertEquals(List.of("Updates", "Status", ready ? "Check" : "Wait"),
                    painter.labels.stream().map(Label::value).toList());
        }
    }

    @Test void hoveredSegmentedChoiceKeepsItsSelection() {
        var choice = new Segmented(List.of("A", "B"), () -> 0, i -> {}, STYLE, COLORS);
        choice.onHoverChanged(true);
        assertEquals(COLORS.background(), fills(choice).getFirst());
        assertTrue(fills(choice).contains(COLORS.accent()));
    }

    @Test void hoveredButtonsKeepFocusAndDoNotBakeHover() {
        Button button = new Button("Go", () -> {}, STYLE, COLORS);
        button.onHoverChanged(true);
        button.onFocusChanged(true);
        assertEquals(COLORS.hover(), fills(button).getLast());
        try {
            Control.neutralPaint(true);
            assertEquals(List.of(COLORS.background()), fills(button));
        } finally {
            Control.neutralPaint(false);
        }
        button.onPointerDown(new PointerEvent(5, 5, 0, 0));
        assertEquals(COLORS.pressed(), fills(button).getLast());
    }
}
